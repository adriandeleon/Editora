package com.editora.agent;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/**
 * How {@link AcpClient} reaches its agent: the newline-delimited JSON-RPC stream to and from it. A child
 * process's stdio ({@link ProcessAcpTransport}, every external agent) or a pair of in-memory pipes to an agent
 * running inside the editor ({@link InProcessAcpTransport}). The client owns the protocol; a transport only
 * opens, reports and stops the connection.
 */
public interface AcpTransport {

    /** Opens a fresh connection to a new agent whose working folder is {@code cwd}. */
    Connection open(Path cwd) throws IOException;

    /** What the log says when the agent cannot be opened (a command line, an agent's name). */
    String describe();

    /** One running agent. */
    interface Connection {

        /** The agent's messages to the client. Ends when the agent is gone. */
        InputStream input();

        /** The client's messages to the agent. A write may block while the agent is not reading. */
        OutputStream output();

        boolean isAlive();

        /** The agent's exit status once {@link #input} has ended: 0 for a clean end, -1 while still running. */
        int exitCode();

        /** Stops the agent and releases a thread blocked writing to it. Idempotent. */
        void kill();

        /** Completes once the agent has ended, whether it stopped by itself or was killed. */
        CompletableFuture<Void> ended();
    }
}
