package com.editora.collab.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLSocket;

import com.editora.collab.CollabCodec;
import com.editora.collab.Frames;
import com.editora.collab.Handshake;
import com.editora.collab.Invite;
import org.jspecify.annotations.Nullable;

/**
 * A guest's way in: TLS to the host named by an {@link Invite}, accepting only the certificate it pins; the
 * {@link Handshake} with the invitation's token (or, coming back, the resume secret); the SSH key's signature over
 * the host's challenge; then the host's welcome or refusal. Blocking: run it off the FX thread.
 */
public final class CollabConnector {

    static final int CONNECT_TIMEOUT_MILLIS = 10_000;
    static final int HANDSHAKE_TIMEOUT_MILLIS = 15_000;
    /** How long to wait for the host to decide: a little longer than the host waits itself. */
    static final int ADMIT_WAIT_MILLIS = (int) CollabServer.ADMIT_TIMEOUT_MILLIS + 15_000;

    private CollabConnector() {}

    /** In, with the host's welcome and a started link. */
    public record Joined(Handshake.Welcome welcome, String hostName, StreamLink link) {}

    /** The host said no; {@link #reason()} is one of {@code Handshake.REFUSED_*}. */
    public static final class Refused extends IOException {
        @java.io.Serial
        private static final long serialVersionUID = 1L;

        private final String reason;

        public Refused(String reason) {
            super("refused: " + reason);
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }

    /**
     * Connects and goes through the handshake.
     *
     * @param resume null on a first join (the invitation's token is used), the welcome's resume secret on a
     *     reconnect
     * @throws Refused if the host refused
     * @throws IOException if the host could not be reached, did not present the pinned certificate, or broke the
     *     handshake
     */
    public static Joined connect(Invite invite, String name, KeySigner signer, @Nullable String resume, Executor owner)
            throws IOException {
        SSLSocket s;
        try {
            s = (SSLSocket) TlsIdentity.pinned(invite.certFingerprint())
                    .getSocketFactory()
                    .createSocket();
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
        boolean handedOver = false;
        try {
            String host = invite.host().startsWith("[")
                    ? invite.host().substring(1, invite.host().length() - 1)
                    : invite.host();
            s.connect(new InetSocketAddress(host, invite.port()), CONNECT_TIMEOUT_MILLIS);
            s.setEnabledProtocols(new String[] {"TLSv1.3"});
            s.setSoTimeout(HANDSHAKE_TIMEOUT_MILLIS);
            s.startHandshake(); // throws unless the host presents the pinned certificate
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            write(
                    out,
                    new Handshake.Hello(
                            Handshake.PROTOCOL,
                            name,
                            signer.publicKey(),
                            resume == null ? invite.token() : null,
                            resume));
            Handshake.Challenge challenge = expect(read(in), Handshake.Challenge.class);
            byte[] nonce = Base64.getDecoder().decode(challenge.nonce());
            if (nonce.length < 32) {
                throw new IOException("the host's challenge is too short");
            }
            KeySigner.Signed signed =
                    signer.sign(Handshake.proofData(nonce, invite.certFingerprint(), name, signer.publicKey()));
            write(
                    out,
                    new Handshake.Proof(signed.algorithm(), Base64.getEncoder().encodeToString(signed.signature())));
            s.setSoTimeout(ADMIT_WAIT_MILLIS);
            Handshake.Welcome welcome = expect(read(in), Handshake.Welcome.class);
            StreamLink link = new StreamLink(s, owner, Frames.MAX_FRAME).start();
            handedOver = true;
            return new Joined(welcome, challenge.hostName(), link);
        } catch (CollabCodec.MalformedMessageException | IllegalArgumentException e) {
            throw new IOException("the host broke the handshake: " + e.getMessage(), e);
        } finally {
            if (!handedOver) {
                try {
                    s.close();
                } catch (IOException ignored) {
                    // closing anyway
                }
            }
        }
    }

    private static <T extends Handshake> T expect(@Nullable Handshake m, Class<T> type) throws IOException {
        if (m instanceof Handshake.Refused r) {
            throw new Refused(r.reason());
        }
        if (!type.isInstance(m)) {
            throw new IOException(
                    "the host sent " + (m == null ? "nothing" : m.getClass().getSimpleName()));
        }
        return type.cast(m);
    }

    private static @Nullable Handshake read(InputStream in) throws IOException, CollabCodec.MalformedMessageException {
        String frame = Frames.read(in, CollabServer.MAX_HANDSHAKE_FRAME);
        return frame == null ? null : Handshake.decode(frame);
    }

    private static void write(OutputStream out, Handshake m) throws IOException {
        Frames.write(out, Handshake.encode(m));
        out.flush();
    }
}
