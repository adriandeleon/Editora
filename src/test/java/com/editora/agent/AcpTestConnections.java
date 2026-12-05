package com.editora.agent;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;

/** Stand-in {@link AcpTransport.Connection}s for tests that attach to an {@link AcpClient} without starting one. */
final class AcpTestConnections {

    private AcpTestConnections() {}

    /** A connection that stays alive, sends nothing, and writes to {@code sent}. */
    static AcpTransport.Connection alive(OutputStream sent) {
        return new AcpTransport.Connection() {
            @Override
            public InputStream input() {
                return InputStream.nullInputStream();
            }

            @Override
            public OutputStream output() {
                return sent;
            }

            @Override
            public boolean isAlive() {
                return true;
            }

            @Override
            public int exitCode() {
                return -1;
            }

            @Override
            public void kill() {}

            @Override
            public CompletableFuture<Void> ended() {
                return new CompletableFuture<>();
            }
        };
    }
}
