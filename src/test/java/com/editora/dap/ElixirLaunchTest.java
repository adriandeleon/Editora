package com.editora.dap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which deaths of ElixirLS's debug adapter are its boot race ({@link ElixirLaunch#diedBooting}). */
class ElixirLaunchTest {

    @Test
    void theBootRaceIsAVmStoppedWhileWritingToTheOutputServer() {
        // as AdapterStderr keeps CI's line (ElixirLS 0.31.1, OTP 27.3): the reason's binary as text, cut by the VM
        assertTrue(ElixirLaunch.diedBooting("running launch.sh\nInstall complete\nRuntime terminating during boot"
                + " ({badarg,[{io,put_chars,[standard_error,[<<\"** (EXIT from #PID<0.95.0>) exited in:"
                + " GenServer.call(ElixirLS.DebugAdapter.Output, {:send_event, %GenDAP.Events.OutputEvent{body:"
                + " %{output: \\\"** (ArgumentError) argument error\\\\n    (erts 15.2.7.4) :erlang.group_leader(…"));
    }

    @Test
    void otherDeathsAreNot() {
        assertFalse(ElixirLaunch.diedBooting("Runtime terminating during boot ({'cannot load',elixir,get_files})"));
        assertFalse(ElixirLaunch.diedBooting("** (Mix) The application \"debugger\" could not be found"));
        assertFalse(ElixirLaunch.diedBooting(""));
    }
}
