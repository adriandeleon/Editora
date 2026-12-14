package com.editora.agent;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * An ACP agent that runs inside the editor (the Editora Agent): the same newline-delimited JSON-RPC as an
 * external agent, over two in-memory {@link BytePipe}s instead of a child process's stdio, so {@link AcpClient}
 * and everything behind it (the panel, the fs guard, the permission dialog) treat it like any other agent.
 *
 * <p>Each {@link #open} runs a fresh {@link Server} on its own daemon thread. The server returning ends the agent
 * with status 0, throwing ends it with status 1; either way the client's reader sees the end of the stream. A
 * kill closes both pipes, so a server blocked reading or writing fails at once, and interrupts its thread.
 */
public final class InProcessAcpTransport implements AcpTransport {

    private static final Logger LOG = Logger.getLogger(InProcessAcpTransport.class.getName());

    /** The agent side of the connection. */
    @FunctionalInterface
    public interface Server {
        /**
         * Serves one connection until {@code in} ends or the agent decides to stop. {@code cwd} is the folder the
         * client opened the agent in; sessions still name their own.
         */
        void serve(InputStream in, OutputStream out, Path cwd) throws Exception;
    }

    private final String name;
    private final Server server;

    public InProcessAcpTransport(String name, Server server) {
        this.name = name;
        this.server = server;
    }

    @Override
    public String describe() {
        return name + " (in-process)";
    }

    @Override
    public Connection open(Path cwd) {
        BytePipe toAgent = new BytePipe();
        BytePipe toClient = new BytePipe();
        CompletableFuture<Void> ended = new CompletableFuture<>();
        int[] status = {-1};
        Thread thread = new Thread(
                () -> {
                    int code = 0;
                    try {
                        server.serve(toAgent.source, toClient.sink, cwd);
                    } catch (Exception | Error e) {
                        code = 1;
                        if (!toAgent.isReaderClosed()) { // a kill makes the server's own read fail: not news
                            LOG.log(Level.WARNING, "In-process agent " + name + " failed", e);
                        }
                    } finally {
                        synchronized (status) {
                            status[0] = code;
                        }
                        toClient.closeSink(); // the client's reader sees the end of the stream
                        toAgent.closeSource();
                        ended.complete(null);
                    }
                },
                "acp-inprocess-" + name);
        thread.setDaemon(true);
        thread.start();
        return new Connection() {
            @Override
            public InputStream input() {
                return toClient.source;
            }

            @Override
            public OutputStream output() {
                return toAgent.sink;
            }

            @Override
            public boolean isAlive() {
                // Its status is set before the client's stream closes, and the client reports the exit as soon as
                // that stream ends: by then {@code ended} may not have completed yet, but the status is known.
                synchronized (status) {
                    return status[0] == -1;
                }
            }

            @Override
            public int exitCode() {
                synchronized (status) {
                    return status[0];
                }
            }

            @Override
            public void kill() {
                toAgent.closeSource(); // the server's next read (or a blocked one) fails
                toAgent.closeSink();
                toClient.closeSink(); // the client's reader ends
                thread.interrupt();
            }

            @Override
            public CompletableFuture<Void> ended() {
                return ended;
            }
        };
    }
}
