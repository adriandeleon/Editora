package com.editora.dap.jvm;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.process.ProcessRegistry;
import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.InitializeRequestArguments;
import org.eclipse.lsp4j.debug.launch.DSPLauncher;
import org.eclipse.lsp4j.debug.services.IDebugProtocolClient;
import org.eclipse.lsp4j.debug.services.IDebugProtocolServer;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Editora's in-process JVM adapter is reached over an in-memory connection, not a port another local user could
 * connect to first and have it run a command (M4). The program it starts is tracked, so a quit or crash of Editora
 * ends it, and a Stop while the program is still starting leaves no JVM behind (M3).
 */
class JvmDebugAdapterLifecycleTest {

    private record Session(
            IDebugProtocolServer server, JvmDebugServer.Connection connection, JvmDebugAdapter adapter) {}

    private static Session open() throws Exception {
        JvmDebugAdapter adapter = new JvmDebugAdapter();
        JvmDebugServer.Connection connection = JvmDebugServer.open(adapter);
        Launcher<IDebugProtocolServer> launcher = DSPLauncher.createClientLauncher(
                new IDebugProtocolClient() {}, connection.fromAdapter(), connection.toAdapter());
        launcher.startListening();
        IDebugProtocolServer server = launcher.getRemoteProxy();
        InitializeRequestArguments init = new InitializeRequestArguments();
        init.setAdapterID("editora-jvm");
        init.setLinesStartAt1(true);
        init.setPathFormat("path");
        Capabilities caps = server.initialize(init).get(30, TimeUnit.SECONDS);
        assertNotNull(caps, "the adapter answers over the in-memory connection");
        return new Session(server, connection, adapter);
    }

    private static boolean anyRunning(String marker) {
        return ProcessHandle.allProcesses()
                .anyMatch(h ->
                        h.info().commandLine().map(c -> c.contains(marker)).orElse(false)
                                || h.info()
                                        .arguments()
                                        .map(a -> String.join(" ", a).contains(marker))
                                        .orElse(false));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aStopWhileTheProgramStartsLeavesNoJvmBehind(@TempDir Path dir) throws Exception {
        Path marker = Files.createDirectories(dir.resolve("never-left-running"));
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        // A launcher that starts the JVM in the background after a moment, as sbt or Gradle compiling first does.
        String script = "(sleep 2; exec '" + java + "' -cp '" + marker + "' NoSuchMain) & wait";
        Session s = open();
        CompletableFuture<Void> launched = s.server()
                .launch(Map.of(
                        "argv",
                        List.of("/bin/sh", "-c", script),
                        "cwd",
                        dir.toString(),
                        "jvmOptionsVariable",
                        "JDK_JAVA_OPTIONS",
                        "connectTimeoutMs",
                        60_000,
                        "language",
                        "scala"));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!anyRunning(marker.toString()) && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }

        Process launcher = s.adapter().processForTest();
        assertNotNull(launcher, "precondition: the adapter started the launcher");
        assertTrue(
                ProcessRegistry.isTracked(launcher),
                "the program is tracked, so quitting or a crash of Editora does not leave it running (M3)");

        s.connection().close(); // the Debug panel's Stop: the connection to the adapter closes

        Thread.sleep(5_000); // past the moment the launcher would have started the JVM
        assertFalse(
                anyRunning(marker.toString()),
                "no launcher left, no JVM started after the Stop, nor one waiting suspended");

        launched.cancel(true);
    }
}
