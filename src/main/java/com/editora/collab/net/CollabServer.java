package com.editora.collab.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

import com.editora.collab.CollabCodec;
import com.editora.collab.Frames;
import com.editora.collab.Handshake;
import org.jspecify.annotations.Nullable;

/**
 * The host's listening socket: TLS 1.3 with the session's {@link TlsIdentity}, and for each connection the
 * {@link Handshake} — a hello, a challenge, the guest's signature over it, checked — before the session is asked
 * whether to let the guest in ({@link Gate#arrived}, which may ask the host). An admitted guest gets its welcome and
 * becomes a {@link StreamLink} handed to the session on the owner thread; anyone else gets a refusal and is
 * disconnected.
 *
 * <p>Limits: at most {@link #MAX_HANDSHAKES} connections in their handshake at once (more are closed at once), a
 * handshake frame of at most {@link #MAX_HANDSHAKE_FRAME} bytes, {@link #HANDSHAKE_TIMEOUT_MILLIS} for the guest to
 * say each thing, and {@link #ADMIT_TIMEOUT_MILLIS} for the host to decide.
 */
public final class CollabServer implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(CollabServer.class.getName());

    static final int MAX_HANDSHAKES = 8;
    static final int MAX_HANDSHAKE_FRAME = 16 * 1024;
    static final int HANDSHAKE_TIMEOUT_MILLIS = 15_000;
    static final long ADMIT_TIMEOUT_MILLIS = 180_000;

    /** A guest that has proved it holds {@code publicKey}, asking to come in. */
    public record Arrival(
            String name,
            String publicKey,
            String fingerprint,
            @Nullable String token,
            @Nullable String resume) {}

    /** The session's answer to an {@link Arrival}. */
    public record Decision(boolean admitted, String peer, String role, String resume, boolean resumed, String refusal) {

        public static Decision admit(String peer, String role, String resume, boolean resumed) {
            return new Decision(true, peer, role, resume, resumed, "");
        }

        public static Decision refuse(String reason) {
            return new Decision(false, "", "", "", false, reason);
        }
    }

    /** The session's side of the door. Both run on the owner thread. */
    public interface Gate {
        /** Whether to let {@code arrival} in; may ask the host, and answer later. */
        CompletableFuture<Decision> arrived(Arrival arrival);

        /** An admitted guest's link, after its welcome was sent. */
        void admitted(Decision decision, Arrival arrival, StreamLink link);
    }

    private final TlsIdentity identity;
    private final SSLServerSocket server;
    private final String hostName;
    private final String doc;
    private final boolean project;
    private final Executor owner;
    private final Gate gate;
    private final KeyVerifier verifier;
    private final Semaphore handshakes = new Semaphore(MAX_HANDSHAKES);
    private final SecureRandom random = new SecureRandom();
    private volatile boolean closed;

    public CollabServer(
            TlsIdentity identity,
            InetAddress bind,
            int port,
            String hostName,
            String doc,
            boolean project,
            Executor owner,
            Gate gate,
            KeyVerifier verifier)
            throws IOException, GeneralSecurityException {
        this.identity = identity;
        this.hostName = hostName;
        this.doc = doc;
        this.project = project;
        this.owner = owner;
        this.gate = gate;
        this.verifier = verifier;
        this.server = (SSLServerSocket)
                identity.serverContext().getServerSocketFactory().createServerSocket(port, 50, bind);
        server.setEnabledProtocols(new String[] {"TLSv1.3"});
        server.setNeedClientAuth(false);
        Thread.ofVirtual().name("collab-accept").start(this::acceptLoop);
    }

    /** The port listened on (the one chosen, when 0 was asked for). */
    public int port() {
        return server.getLocalPort();
    }

    /** The address listened on: every interface, or loopback only when shared through an SSH host. */
    public InetAddress boundAddress() {
        return server.getInetAddress();
    }

    public TlsIdentity identity() {
        return identity;
    }

    @Override
    public void close() {
        closed = true;
        try {
            server.close();
        } catch (IOException ignored) {
            // closing anyway
        }
    }

    private void acceptLoop() {
        while (!closed) {
            Socket s;
            try {
                s = server.accept();
            } catch (IOException e) {
                if (!closed) {
                    LOG.log(Level.WARNING, "Live collaboration stopped listening: " + e.getMessage());
                }
                return;
            }
            if (!handshakes.tryAcquire()) {
                quietly(s); // too many at once: a flood, not a person
                continue;
            }
            Thread.ofVirtual().name("collab-handshake").start(() -> {
                try {
                    handshake((SSLSocket) s);
                } finally {
                    handshakes.release();
                }
            });
        }
    }

    private void handshake(SSLSocket s) {
        boolean handedOver = false;
        try {
            s.setSoTimeout(HANDSHAKE_TIMEOUT_MILLIS);
            s.startHandshake();
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            if (!(read(in) instanceof Handshake.Hello hello)) {
                return;
            }
            if (hello.protocol() != Handshake.PROTOCOL) {
                refuse(out, Handshake.REFUSED_VERSION);
                return;
            }
            byte[] nonce = new byte[32];
            random.nextBytes(nonce);
            write(out, new Handshake.Challenge(java.util.Base64.getEncoder().encodeToString(nonce), hostName));
            if (!(read(in) instanceof Handshake.Proof proof)) {
                return;
            }
            byte[] data = Handshake.proofData(nonce, identity.fingerprint(), hello.name(), hello.publicKey());
            String fingerprint = verifier.verify(
                    hello.publicKey(),
                    proof.algorithm(),
                    java.util.Base64.getDecoder().decode(proof.signature()),
                    data);
            if (fingerprint == null) {
                refuse(out, Handshake.REFUSED_PROOF);
                return;
            }
            Arrival arrival = new Arrival(hello.name(), hello.publicKey(), fingerprint, hello.token(), hello.resume());
            CompletableFuture<Decision> asked = new CompletableFuture<>();
            owner.execute(() -> {
                if (closed) {
                    asked.complete(Decision.refuse(Handshake.REFUSED_ENDED));
                    return;
                }
                gate.arrived(arrival).whenComplete((d, failure) -> {
                    if (failure != null) {
                        asked.complete(Decision.refuse(Handshake.REFUSED_BY_HOST));
                    } else {
                        asked.complete(d);
                    }
                });
            });
            Decision decision;
            try {
                decision = asked.get(ADMIT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                decision = Decision.refuse(Handshake.REFUSED_TIMEOUT);
            }
            if (!decision.admitted() || closed) {
                refuse(out, closed ? Handshake.REFUSED_ENDED : decision.refusal());
                return;
            }
            write(
                    out,
                    new Handshake.Welcome(
                            decision.peer(), decision.role(), doc, project, decision.resume(), decision.resumed()));
            StreamLink link = new StreamLink(s, owner, Frames.MAX_FRAME).start();
            handedOver = true;
            Decision admitted = decision;
            owner.execute(() -> gate.admitted(admitted, arrival, link));
        } catch (IOException | IllegalArgumentException | CollabCodec.MalformedMessageException e) {
            LOG.log(Level.FINE, "A live-collaboration handshake failed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException e) {
            LOG.log(Level.FINE, "Admission failed: " + e.getMessage());
        } finally {
            if (!handedOver) {
                quietly(s);
            }
        }
    }

    private static @Nullable Handshake read(InputStream in) throws IOException, CollabCodec.MalformedMessageException {
        String frame = Frames.read(in, MAX_HANDSHAKE_FRAME);
        return frame == null ? null : Handshake.decode(frame);
    }

    private static void write(OutputStream out, Handshake m) throws IOException {
        Frames.write(out, Handshake.encode(m));
        out.flush();
    }

    private static void refuse(OutputStream out, String reason) {
        try {
            write(out, new Handshake.Refused(reason));
        } catch (IOException ignored) {
            // they are gone already
        }
    }

    private static void quietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // nothing to do
        }
    }
}
