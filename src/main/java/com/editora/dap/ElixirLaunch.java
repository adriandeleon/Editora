package com.editora.dap;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.editora.base.Os;
import com.editora.run.ElixirRun;

/**
 * ElixirLS's debug requests ({@link DebugLanguages#ELIXIR}): a {@code mix_task} launch runs a Mix task in the project's
 * folder under Erlang's debugger, the project's modules interpreted. Probed with ElixirLS 0.31.1 on Elixir 1.18 / OTP
 * 27: {@code mix test test/x_test.exs:4} stops in a project module with its variables ({@code a}, {@code b}, {@code
 * sum}), the test at that line alone run; a launch without a Mix project fails ({@code Mix.NoProjectError}), so a lone
 * script is not debugged. Pure.
 */
public final class ElixirLaunch {

    private ElixirLaunch() {}

    /**
     * How long ElixirLS is given to answer {@code launch}. It answers only once {@code mix compile} has run and every
     * module is interpreted: a fresh {@code mix phx.new} app's first launch compiled 20-odd dependencies and timed
     * out at the usual 30 s on CI (its language server, compiling the same project, held the build lock meanwhile).
     * The compiler's output streams to the Debug console while it waits, and Stop ends it.
     */
    public static final Duration LAUNCH_WAIT = Duration.ofMinutes(10);

    /**
     * How many times an adapter that died of the boot race ({@link #diedBooting}) is started again before its death is
     * reported. The starts are not independent: the race is likelier while the machine is busy (the language server
     * compiling the same project as the adapter boots), and on CI a start and its one start again both died. Each
     * costs a few seconds, and nothing of the program has run.
     */
    public static final int BOOT_RETRIES = 3;

    /**
     * Whether the debug adapter whose standard error ends with {@code stderr} (as {@link AdapterStderr} keeps it, its
     * Erlang binaries as text) died of ElixirLS's boot race. Its {@code ElixirLS.DebugAdapter.main} first sends the VM's
     * output to its {@code Output} server, which starts only later: it walks {@code :erlang.processes()} setting each
     * one's group leader, and a process that has exited by then (one of those {@code Mix.install} has just finished
     * with: its build lock's acceptor, a compiler worker) makes {@code :erlang.group_leader/2} raise. The error's report
     * goes to that server, not started yet, and the VM stops: "Runtime terminating during boot", the {@code Output}
     * call in its reason. Nothing has run: the adapter is started again ({@code SessionEvents}). Seen on CI (ElixirLS
     * 0.31.1, OTP 27.3) in about one start in ten, never on a faster machine. Pure.
     */
    public static boolean diedBooting(String stderr) {
        return stderr.contains("Runtime terminating during boot") && stderr.contains("ElixirLS.DebugAdapter.Output");
    }

    /** ElixirLS's configuration type. */
    public static final String TYPE = "mix_task";

    /** The adapter's script in an ElixirLS release: {@code debug_adapter.sh}, {@code debug_adapter.bat} on Windows. */
    public static String adapterFile() {
        return Os.isWindows() ? "debug_adapter.bat" : "debug_adapter.sh";
    }

    /**
     * The {@code launch} for {@code plan}, a Mix task's ({@link ElixirRun.Kind#TESTS}, {@link ElixirRun.Kind#MIX_RUN},
     * {@link ElixirRun.Kind#PHOENIX}).
     */
    public static Map<String, Object> launch(ElixirRun.Plan plan) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", TYPE);
        m.put("name", "Editora (Elixir)");
        m.put("request", "launch");
        m.put("task", plan.task());
        m.put("taskArgs", plan.taskArgs());
        m.put(
                "projectDir",
                Objects.requireNonNull(plan.project(), "a Mix task needs its project")
                        .toString());
        m.put("startApps", plan.kind() == ElixirRun.Kind.TESTS); // mix test starts them; mix run does itself
        if (plan.kind() == ElixirRun.Kind.PHOENIX) {
            // phx.server returns once the endpoint is up; the server runs on. Without this ElixirLS reports the session
            // ended right then (probed with ElixirLS 0.31.1 and Phoenix 1.8), and Editora would end it.
            m.put("exitAfterTaskReturns", false);
        }
        if (!plan.requireFiles().isEmpty()) {
            m.put("requireFiles", plan.requireFiles());
        }
        return m;
    }
}
