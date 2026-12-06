package com.editora.dap.jvm;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.lsp4j.debug.launch.DSPLauncher;
import org.eclipse.lsp4j.debug.services.IDebugProtocolClient;
import org.eclipse.lsp4j.jsonrpc.Launcher;

/**
 * Serves one {@link JvmDebugAdapter} session inside Editora's own process, over an in-memory connection
 * ({@link #open}), so the Debug panel's {@code DapClient} talks to it exactly as it talks to java-debug or
 * js-debug: the Debug Adapter Protocol. Nothing is installed and no second JVM runs the adapter; the program being debugged
 * is the only process started.
 *
 * <p>The port accepts a single connection and then closes; the session ends when that connection does.
 */
public final class JvmDebugServer {

    private static final Logger LOG = Logger.getLogger(JvmDebugServer.class.getName());

    private JvmDebugServer() {}

    /** The client's ends of an in-memory connection to an adapter; closing it ends the session. */
    public record Connection(InputStream fromAdapter, OutputStream toAdapter, AutoCloseable transport)
            implements AutoCloseable {
        @Override
        public void close() throws Exception {
            transport.close();
        }
    }

    /**
     * Connects {@code adapter} to the returned streams, in this process: a daemon thread runs the session until
     * either end closes, then disposes the adapter. The adapter launches whatever {@code argv} its client sends, so
     * it is never reachable from outside: a loopback port accepted the first local connection, any user's, and ran
     * the command it was sent (LSP/DAP review 2026-12-06, M4).
     */
    public static Connection open(JvmDebugAdapter adapter) {
        MemoryPipe toAdapter = new MemoryPipe();
        MemoryPipe fromAdapter = new MemoryPipe();
        AutoCloseable transport = () -> {
            toAdapter.close();
            fromAdapter.close();
        };
        Thread.ofPlatform().daemon().name("jvm-debug-adapter").start(() -> {
            try {
                Launcher<IDebugProtocolClient> launcher =
                        DSPLauncher.createServerLauncher(adapter, toAdapter.in(), fromAdapter.out());
                adapter.connect(launcher.getRemoteProxy());
                launcher.startListening().get();
            } catch (ExecutionException e) {
                LOG.log(Level.FINE, "JVM debug session ended", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                toAdapter.close();
                fromAdapter.close();
                adapter.dispose();
            }
        });
        return new Connection(fromAdapter.in(), toAdapter.out(), transport);
    }

    /**
     * TESTS ONLY: opens a loopback port for {@code adapter} and returns it; a daemon thread accepts the client and
     * runs the session until the connection closes, then disposes the adapter. Editora itself uses {@link #open}.
     */
    static int start(JvmDebugAdapter adapter) throws IOException {
        ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        Thread.ofPlatform().daemon().name("jvm-debug-adapter").start(() -> serve(server, adapter));
        return server.getLocalPort();
    }

    private static void serve(ServerSocket server, JvmDebugAdapter adapter) {
        try (server) {
            server.setSoTimeout(30_000); // the client connects at once; a session nobody opens must not linger
            try (Socket socket = server.accept()) {
                server.close();
                Launcher<IDebugProtocolClient> launcher =
                        DSPLauncher.createServerLauncher(adapter, socket.getInputStream(), socket.getOutputStream());
                adapter.connect(launcher.getRemoteProxy());
                launcher.startListening().get();
            }
        } catch (ExecutionException | IOException e) {
            LOG.log(Level.FINE, "JVM debug session ended", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            adapter.dispose();
        }
    }
}
