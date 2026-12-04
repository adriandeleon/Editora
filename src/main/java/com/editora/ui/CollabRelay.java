package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.collab.Invite;
import com.editora.collab.net.GuestSession;
import com.editora.process.ExecTargets;
import com.editora.process.PortForward;
import com.editora.vfs.RemoteConnection;
import com.editora.vfs.RemoteFileSystems;
import org.jspecify.annotations.Nullable;

/**
 * A live-collaboration session through an SSH host both people can log in to (phase 3d): nothing is installed
 * there and no port is opened to the network. The host's own SSH login there forwards a port on that machine's
 * loopback interface back to its session ({@link Listening}); each guest's own SSH login forwards a port of its
 * machine to that one ({@link #route}). The session's TLS runs end to end through both forwards, pinned by the
 * invitation, so the SSH host sees only ciphertext and cannot stand in for the host.
 */
final class CollabRelay {

    private static final Logger LOG = Logger.getLogger(CollabRelay.class.getName());

    /** How long a login to the SSH host may take, prompts included. */
    static final long LOGIN_WAIT_MILLIS = 180_000;

    /** How often the host checks that its SSH connection (and so its forward) is still there. */
    static final long WATCH_MILLIS = 5_000;

    /** How a window logs in to an SSH host: {@code onRoot} gets the connection's {@code /}, or null, on the FX thread. */
    @FunctionalInterface
    interface Ssh {
        void connect(RemoteConnection conn, Consumer<@Nullable Path> onRoot);
    }

    private CollabRelay() {}

    /** Logs in to {@code conn} from a thread that is not the FX thread, and waits; the connection's {@code /}. */
    static Path login(Ssh ssh, RemoteConnection conn) throws IOException {
        CompletableFuture<@Nullable Path> root = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ssh.connect(conn, root::complete);
            } catch (RuntimeException e) {
                root.completeExceptionally(e);
            }
        });
        try {
            Path p = root.get(LOGIN_WAIT_MILLIS, TimeUnit.MILLISECONDS);
            if (p == null) {
                throw new IOException("could not log in to " + conn.displayLabel());
            }
            return p;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted logging in to " + conn.displayLabel(), e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("could not log in to " + conn.displayLabel(), e);
        }
    }

    private static ExecTargets.Forwarding target(Path root, RemoteConnection conn) throws IOException {
        ExecTargets.Forwarding f = ExecTargets.forwardingFor(root);
        if (f == null) {
            throw new IOException("no SSH connection to " + conn.displayLabel());
        }
        return f;
    }

    /**
     * The host's side: a port on the SSH host's loopback interface forwarded to {@code localPort} (where the session
     * listens, on loopback only). If the SSH connection drops, it logs in again and asks for the same port, so the
     * invitations already sent keep working. Blocking: open it off the FX thread.
     */
    static final class Listening implements AutoCloseable {
        private final Ssh ssh;
        private final RemoteConnection conn;
        private final String publicName;
        private final int localPort;
        private volatile Path root;
        private volatile PortForward forward;
        private final int remotePort;
        private volatile boolean closed;
        private final Thread watch;

        private Listening(Ssh ssh, RemoteConnection conn, String publicName, int localPort) throws IOException {
            this.ssh = ssh;
            this.conn = conn;
            this.publicName = publicName;
            this.localPort = localPort;
            this.root = login(ssh, conn);
            this.forward = target(root, conn).forwardFromTarget(localPort, 0);
            this.remotePort = forward.localPort();
            this.watch = Thread.ofVirtual().name("collab-relay-watch").start(this::watchLoop);
        }

        /** Logs in to {@code conn} and forwards a port there to {@code localPort}. Blocking. */
        static Listening open(Ssh ssh, RemoteConnection conn, String publicName, int localPort) throws IOException {
            return new Listening(ssh, conn, publicName, localPort);
        }

        /** The SSH host as the invitation names it: {@code host} or {@code host:port}. */
        String publicName() {
            return publicName;
        }

        /** The port the session is reached at on the SSH host. */
        int remotePort() {
            return remotePort;
        }

        /** The invitation {@code direct} (the session's own) as guests use it: through the SSH host. */
        Invite invite(Invite direct) {
            return direct.throughRelay(publicName, remotePort);
        }

        private void watchLoop() {
            while (!closed) {
                try {
                    Thread.sleep(WATCH_MILLIS);
                } catch (InterruptedException e) {
                    return;
                }
                if (closed || !RemoteFileSystems.isDisconnected(root)) {
                    continue;
                }
                try {
                    Path again = login(ssh, conn);
                    PortForward f = target(again, conn).forwardFromTarget(localPort, remotePort);
                    root = again;
                    forward = f;
                    if (closed) {
                        f.close();
                    }
                } catch (IOException e) {
                    LOG.log(Level.INFO, "Could not forward through " + publicName + " again: " + e.getMessage());
                }
            }
        }

        @Override
        public void close() {
            closed = true;
            watch.interrupt();
            forward.close();
        }
    }

    /**
     * A guest's way to the host through {@code invite}'s SSH host: logs in there (with the guest's own login, by
     * {@code connectionFor}) and forwards a port of this machine to the session's port there — again on an attempt
     * after the connection dropped. Close it when the session is over.
     */
    static final class Route implements GuestSession.Route, AutoCloseable {
        private final Ssh ssh;
        private final RemoteConnection conn;
        private final Invite invite;
        private @Nullable Path root;
        private @Nullable PortForward forward;
        private boolean closed;

        Route(Ssh ssh, RemoteConnection conn, Invite invite) {
            this.ssh = ssh;
            this.conn = conn;
            this.invite = invite;
        }

        @Override
        public synchronized Invite dial() throws IOException {
            if (closed) {
                throw new IOException("left");
            }
            Path r = root;
            PortForward f = forward;
            if (r == null || f == null || RemoteFileSystems.isDisconnected(r)) {
                if (f != null) {
                    f.close();
                }
                r = login(ssh, conn);
                f = target(r, conn).forwardLocal("127.0.0.1", invite.port());
                root = r;
                forward = f;
            }
            return invite.atLocalPort(f.localPort());
        }

        @Override
        public synchronized void close() {
            closed = true;
            PortForward f = forward;
            forward = null;
            if (f != null) {
                f.close();
            }
        }
    }
}
