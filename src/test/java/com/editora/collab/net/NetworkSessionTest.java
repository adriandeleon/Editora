package com.editora.collab.net;

import java.io.IOException;
import java.net.InetAddress;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.editora.collab.DocumentPort;
import com.editora.collab.GuestEndpoint;
import com.editora.collab.GuestShare;
import com.editora.collab.Handshake;
import com.editora.collab.HostEndpoint;
import com.editora.collab.HostShare;
import com.editora.collab.Invite;
import com.editora.collab.Selection;
import com.editora.collab.SessionMessage;
import com.editora.collab.TextOp;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A host and guests over real TLS on the loopback interface: joining with an invitation and a key proof, the host's
 * refusal, a spent or forged token, a forged proof, the wrong pinned certificate, a viewer's edit, and a dropped
 * connection coming back with its edits intact. The editors are strings; the owner thread is a single-thread
 * executor standing in for the FX thread. Keys are plain Ed25519 pairs here (the SSH layer has its own test).
 */
class NetworkSessionTest {

    private ExecutorService owner;
    private final List<AutoCloseable> closing = new ArrayList<>();

    @BeforeEach
    void start() {
        owner = Executors.newSingleThreadExecutor(
                r -> Thread.ofPlatform().daemon().name("owner").unstarted(r));
    }

    @AfterEach
    void stop() throws Exception {
        for (AutoCloseable c : closing) {
            on(() -> {
                c.close();
                return null;
            });
        }
        owner.shutdownNow();
    }

    /** {@link #on} for a condition to wait on: a failure is the condition not holding. */
    private boolean holds(Callable<Boolean> check) {
        try {
            return on(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Runs {@code work} on the owner thread and waits for it. */
    private <T> T on(Callable<T> work) throws Exception {
        return owner.submit(work).get(30, TimeUnit.SECONDS);
    }

    /** An editor that is a string. */
    static final class StringPort implements DocumentPort {
        volatile String text;
        volatile boolean ended;
        volatile boolean disconnected;

        StringPort(String text) {
            this.text = text;
        }

        void edit(TextOp op) {
            text = op.apply(text);
        }

        @Override
        public String text() {
            return text;
        }

        @Override
        public void applyRemote(TextOp op, String peer) {
            text = op.apply(text);
        }

        @Override
        public void reset(String t) {
            text = t;
        }

        @Override
        public void peers(Map<String, Selection> selections) {}

        @Override
        public void ended() {
            ended = true;
        }

        @Override
        public void disconnected() {
            disconnected = true;
        }

        @Override
        public void reconnected() {
            disconnected = false;
        }
    }

    /** An Ed25519 key, its "public key" the X.509 encoding in base64, signing and checking with the JDK. */
    static final class TestKey implements KeySigner {
        final KeyPair pair;

        TestKey() throws Exception {
            pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        }

        @Override
        public String publicKey() {
            return "test-ed25519 "
                    + Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        }

        @Override
        public Signed sign(byte[] data) throws IOException {
            try {
                Signature s = Signature.getInstance("Ed25519");
                s.initSign(pair.getPrivate());
                s.update(data);
                return new Signed("test-ed25519", s.sign());
            } catch (Exception e) {
                throw new IOException(e);
            }
        }
    }

    static final KeyVerifier VERIFIER = (publicKey, algorithm, signature, data) -> {
        try {
            if (!algorithm.equals("test-ed25519") || !publicKey.startsWith("test-ed25519 ")) {
                return null;
            }
            byte[] der = Base64.getDecoder().decode(publicKey.substring(13));
            PublicKey key = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(der));
            Signature s = Signature.getInstance("Ed25519");
            s.initVerify(key);
            s.update(data);
            return s.verify(signature)
                    ? "SHA256:"
                            + HexFormat.of()
                                    .formatHex(
                                            MessageDigest.getInstance("SHA-256").digest(der))
                    : null;
        } catch (Exception e) {
            return null;
        }
    };

    private record Host(StringPort port, HostEndpoint endpoint, HostSession session) {}

    private Host host(String text, HostSession.Admitter admitter) throws Exception {
        return host(text, admitter, CollabServer.Timeouts.DEFAULT);
    }

    private Host host(String text, HostSession.Admitter admitter, CollabServer.Timeouts timeouts) throws Exception {
        StringPort port = new StringPort(text);
        HostEndpoint endpoint = new HostEndpoint("notes.txt", "Hana", port, 10_000);
        HostSession session = on(() -> {
            HostShare share = new HostShare("Hana", null, ONE_FILE);
            share.shared("notes.txt", endpoint);
            HostSession s =
                    new HostSession(share, "notes.txt", "Hana", owner, VERIFIER, admitter, System::currentTimeMillis);
            s.timeouts(timeouts);
            s.listen(InetAddress.getLoopbackAddress(), 0);
            return s;
        });
        closing.add(session::stop);
        return new Host(port, endpoint, session);
    }

    /** A share of one file: nothing to list, nothing else to open, saving not asked for here. */
    static final HostShare.Files ONE_FILE = new HostShare.Files() {
        @Override
        public void list(String dir, java.util.function.Consumer<SessionMessage.Listing> answer) {
            answer.accept(new SessionMessage.Listing(dir, List.of(), SessionMessage.REFUSED_NOT_SHARED));
        }

        @Override
        public void open(String doc, java.util.function.Consumer<HostShare.Opened> answer) {
            answer.accept(HostShare.Opened.refused(SessionMessage.REFUSED_NOT_SHARED));
        }

        @Override
        public void save(String doc, java.util.function.Consumer<Boolean> done) {
            done.accept(false);
        }
    };

    private static HostSession.Admitter answer(HostSession.Answer a) {
        return r -> CompletableFuture.completedFuture(a);
    }

    private record Guest(
            StringPort port,
            GuestEndpoint endpoint,
            GuestShare share,
            GuestSession session,
            Handshake.Welcome welcome) {}

    private Guest guest(Invite invite, String name, KeySigner key) throws Exception {
        GuestSession session = new GuestSession(invite, name, key, owner);
        CollabConnector.Joined joined = session.join();
        StringPort port = new StringPort("");
        Handshake.Welcome w = joined.welcome();
        GuestShare share = on(() -> new GuestShare(
                w.peer(),
                Handshake.VIEWER.equals(w.role()),
                null,
                joined.link(),
                (doc, channel) -> new GuestEndpoint(doc, w.peer(), port, channel, true),
                new GuestShare.Listener() {}));
        assertFalse(w.project(), "one file is shared");
        GuestEndpoint endpoint = on(() -> share.open(w.doc()));
        Await.until(() -> holds(endpoint::started), "the guest has the document");
        return new Guest(port, endpoint, share, session, joined.welcome());
    }

    @Test
    void aGuestJoinsAndEditsGoBothWaysOverTls() throws Exception {
        Host h = host("hello", answer(HostSession.Answer.EDITOR));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        Guest g = guest(invite, "Ana", new TestKey());
        assertEquals("hello", g.port().text);
        assertEquals("Ana", g.welcome().peer());
        assertEquals(Handshake.EDITOR, g.welcome().role());

        on(() -> {
            TextOp op = TextOp.builder().retain(5).insert(" world").build();
            g.port().edit(op);
            g.endpoint().localEdit(op, null);
            TextOp mine = TextOp.builder().insert(">").retain(5).build();
            h.port().edit(mine);
            h.endpoint().localEdit(mine, null);
            return null;
        });
        Await.until(() -> h.port().text.equals(g.port().text) && h.port().text.length() == 12, "in step");
        assertEquals(">hello world", h.port().text);
        assertEquals(List.of("Ana"), on(h.endpoint()::guests));
    }

    @Test
    void aSecondPersonWithTheSameNameGetsTheirOwn() throws Exception {
        Host h = host("x", answer(HostSession.Answer.EDITOR));
        guest(on(() -> h.session().invite("127.0.0.1")), "Ana", new TestKey());
        Guest second = guest(on(() -> h.session().invite("127.0.0.1")), "Ana", new TestKey());
        assertEquals("Ana (2)", second.welcome().peer());
    }

    @Test
    void theHostCanSayNo() throws Exception {
        Host h = host("x", answer(HostSession.Answer.REFUSE));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        CollabConnector.Refused r = assertThrows(
                CollabConnector.Refused.class, () -> new GuestSession(invite, "Eve", new TestKey(), owner).join());
        assertEquals(Handshake.REFUSED_BY_HOST, r.reason());
    }

    @Test
    void anInvitationIsGoodOnce() throws Exception {
        Host h = host("x", answer(HostSession.Answer.EDITOR));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        guest(invite, "Ana", new TestKey());
        CollabConnector.Refused r = assertThrows(
                CollabConnector.Refused.class, () -> new GuestSession(invite, "Eve", new TestKey(), owner).join());
        assertEquals(Handshake.REFUSED_TOKEN, r.reason());
        Invite forged =
                new Invite("127.0.0.1", invite.port(), invite.certFingerprint(), "AAAAAAAAAAAAAAAAAAAAAA", "Hana");
        assertEquals(
                Handshake.REFUSED_TOKEN,
                assertThrows(
                                CollabConnector.Refused.class,
                                () -> new GuestSession(forged, "Eve", new TestKey(), owner).join())
                        .reason());
    }

    @Test
    void aProofByAnotherKeyIsRefused() throws Exception {
        Host h = host("x", answer(HostSession.Answer.EDITOR));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        TestKey real = new TestKey();
        TestKey other = new TestKey();
        KeySigner liar = new KeySigner() {
            @Override
            public String publicKey() {
                return real.publicKey(); // claims one key ...
            }

            @Override
            public Signed sign(byte[] data) throws IOException {
                return other.sign(data); // ... signs with another
            }
        };
        assertEquals(
                Handshake.REFUSED_PROOF,
                assertThrows(CollabConnector.Refused.class, () -> new GuestSession(invite, "Eve", liar, owner).join())
                        .reason());
    }

    @Test
    void aHostWithAnotherCertificateIsNotTrusted() throws Exception {
        Host h = host("x", answer(HostSession.Answer.EDITOR));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        Invite wrongPin = new Invite("127.0.0.1", invite.port(), "0".repeat(64), invite.token(), "Hana");
        IOException e =
                assertThrows(IOException.class, () -> new GuestSession(wrongPin, "Ana", new TestKey(), owner).join());
        assertFalse(e instanceof CollabConnector.Refused, "the guest stops it, before saying anything: " + e);
        assertEquals(List.of(), on(h.endpoint()::guests));
    }

    @Test
    void aViewerWatchesAndAnEditFromItDisconnectsIt() throws Exception {
        Host h = host("abc", answer(HostSession.Answer.VIEWER));
        Guest g = guest(on(() -> h.session().invite("127.0.0.1")), "Vic", new TestKey());
        assertEquals(Handshake.VIEWER, g.welcome().role());
        on(() -> {
            TextOp mine = TextOp.builder().retain(3).insert("!").build();
            h.port().edit(mine);
            h.endpoint().localEdit(mine, null);
            return null;
        });
        Await.until(() -> "abc!".equals(g.port().text), "the viewer sees the host's edit");
        on(() -> {
            TextOp op = TextOp.builder().insert("x").retain(4).build(); // its editor would not let it; send anyway
            g.port().edit(op);
            g.endpoint().localEdit(op, null);
            return null;
        });
        Await.until(() -> holds(() -> h.endpoint().guests().isEmpty()), "the host drops a viewer that edits");
        assertEquals("abc!", h.port().text, "and its edit was not applied");
    }

    @Test
    void aDroppedConnectionComesBackWithItsEdits() throws Exception {
        Host h = host("abc", answer(HostSession.Answer.EDITOR));
        Guest g = guest(on(() -> h.session().invite("127.0.0.1")), "Ana", new TestKey());
        g.session().sleeper = millis -> {}; // retry at once
        on(() -> {
            // The network goes: the host's side of the connection breaks.
            h.session().share().disconnect("Ana");
            return null;
        });
        Await.until(() -> g.port().disconnected, "the guest notices");
        assertFalse(g.port().ended, "a dropped connection is not the end");
        on(() -> {
            TextOp mine = TextOp.builder().retain(3).insert("H").build();
            h.port().edit(mine);
            h.endpoint().localEdit(mine, null); // the host goes on meanwhile
            g.session().reconnect(g.share(), s -> {});
            return null;
        });
        Await.until(() -> holds(() -> g.endpoint().started()), "back");
        on(() -> {
            TextOp op = TextOp.builder().insert("G").retain(4).build();
            g.port().edit(op);
            g.endpoint().localEdit(op, null);
            return null;
        });
        Await.until(() -> "GabcH".equals(h.port().text) && "GabcH".equals(g.port().text), "in step after coming back");
        assertEquals(List.of("Ana"), on(h.endpoint()::guests), "the same name, not a new guest");
        assertTrue(on(() -> h.session().participants().getFirst().connected()));
    }

    @Test
    void aResumeSecretNeedsTheSameKey() throws Exception {
        Host h = host("abc", answer(HostSession.Answer.EDITOR));
        Guest g = guest(on(() -> h.session().invite("127.0.0.1")), "Ana", new TestKey());
        Invite invite = g.session().invite();
        IOException e = assertThrows(
                CollabConnector.Refused.class,
                () -> CollabConnector.connect(
                        invite, "Eve", new TestKey(), g.welcome().resume(), owner));
        assertEquals(Handshake.REFUSED_TOKEN, ((CollabConnector.Refused) e).reason());
    }

    @Test
    void stoppingEndsEveryGuest() throws Exception {
        Host h = host("abc", answer(HostSession.Answer.EDITOR));
        Guest g = guest(on(() -> h.session().invite("127.0.0.1")), "Ana", new TestKey());
        on(() -> {
            h.session().stop();
            return null;
        });
        Await.until(() -> g.port().ended, "the guest is told the session is over");
        assertFalse(g.port().disconnected, "ended, not waiting to reconnect");
        var e = assertThrows(
                java.util.concurrent.ExecutionException.class,
                () -> on(() -> h.session().invite("127.0.0.1")));
        assertTrue(e.getCause() instanceof IllegalStateException, "no invitations once stopped: " + e.getCause());
    }

    @Test
    void garbageInsteadOfAHelloIsDropped() throws Exception {
        Host h = host("abc", answer(HostSession.Answer.EDITOR));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        var ctx = TlsIdentity.pinned(invite.certFingerprint());
        try (var s = (javax.net.ssl.SSLSocket) ctx.getSocketFactory().createSocket("127.0.0.1", invite.port())) {
            s.startHandshake();
            com.editora.collab.Frames.write(s.getOutputStream(), "{\"t\":\"hello\"}");
            s.getOutputStream().flush();
            s.setSoTimeout(10_000);
            assertEquals(-1, s.getInputStream().read(), "closed without a word");
        }
        assertEquals(List.of(), on(h.endpoint()::guests));
    }

    @Test
    void aHandshakeTrickledOneByteAtATimeIsCutOff() throws Exception {
        // COLLAB-6: each read had 15 s, the handshake no limit at all, so a byte every 14 s held a slot for days.
        Host h = host("abc", answer(HostSession.Answer.EDITOR), new CollabServer.Timeouts(15_000, 1_000, 180_000));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        var ctx = TlsIdentity.pinned(invite.certFingerprint());
        try (var s = (javax.net.ssl.SSLSocket) ctx.getSocketFactory().createSocket("127.0.0.1", invite.port())) {
            s.startHandshake();
            var out = s.getOutputStream();
            out.write(new byte[] {0, 0, 0x10, 0}); // a 4 KiB frame, which never comes whole
            out.flush();
            // A byte every 100 ms, each well inside the 15 s a read may take.
            var trickle = Executors.newSingleThreadScheduledExecutor();
            trickle.scheduleAtFixedRate(
                    () -> {
                        try {
                            out.write('x');
                            out.flush();
                        } catch (IOException closed) {
                            trickle.shutdown(); // the host hung up: what is wanted
                        }
                    },
                    100,
                    100,
                    TimeUnit.MILLISECONDS);
            closing.add(trickle::shutdownNow);
            s.setSoTimeout(10_000);
            long start = System.nanoTime();
            int got;
            try {
                got = s.getInputStream().read();
            } catch (java.net.SocketTimeoutException stillOpen) {
                throw new AssertionError("still talking after 10 s, though the handshake may take 1 s", stillOpen);
            } catch (IOException reset) {
                got = -1; // hung up on without a close_notify: as good
            }
            assertEquals(-1, got, "hung up on, though every byte came in time");
            long took = (System.nanoTime() - start) / 1_000_000;
            assertTrue(took < 9_000, "cut off after " + took + " ms");
        }
    }

    @Test
    void aGuestsNameCannotPassForAnAgentOrCarryControlCharacters() throws Exception {
        // COLLAB-7: the name was shown as given, in the Admit prompt and to everyone.
        List<String> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        Host h = host("x", r -> {
            asked.add(r.name());
            return CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        });
        Guest g = guest(
                on(() -> h.session().invite("127.0.0.1")), "Claude Code \u00b7 Hana\u202e\n\tlive", new TestKey());
        String peer = g.welcome().peer();
        assertEquals(List.of(peer), asked, "the prompt shows the name the guest gets");
        assertFalse(peer.contains("\u00b7"), peer);
        assertTrue(
                peer.chars().noneMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.FORMAT),
                peer);
        assertTrue(peer.startsWith("Claude Code") && peer.endsWith("live"), peer);

        Guest longName = guest(on(() -> h.session().invite("127.0.0.1")), "A".repeat(1_000), new TestKey());
        assertEquals(
                com.editora.collab.AgentNames.MAX, longName.welcome().peer().length());
        assertEquals("Guest", HostSession.cleanName("\u202e \n"));
    }

    @Test
    void anAdmitPromptLeftTooLongIsWithdrawnAndALateYesLetsNobodyIn() throws Exception {
        // COLLAB-8: the guest was told "timeout", but the prompt stayed, and Let In afterwards admitted a participant.
        var question = new java.util.concurrent.atomic.AtomicReference<CompletableFuture<HostSession.Answer>>();
        Host h = host(
                "x",
                r -> {
                    CompletableFuture<HostSession.Answer> f = new CompletableFuture<>();
                    question.set(f);
                    return f;
                },
                new CollabServer.Timeouts(15_000, 30_000, 500));
        Invite invite = on(() -> h.session().invite("127.0.0.1"));
        CollabConnector.Refused r = assertThrows(
                CollabConnector.Refused.class, () -> new GuestSession(invite, "Ana", new TestKey(), owner).join());
        assertEquals(Handshake.REFUSED_TIMEOUT, r.reason());
        Await.until(() -> question.get() != null && question.get().isCancelled(), "the question is withdrawn");
        on(() -> question.get().complete(HostSession.Answer.EDITOR)); // the host clicks Let In, too late
        on(() -> null); // whatever that set off on the owner thread has run
        assertEquals(List.of(), on(h.session()::participants), "nobody let in");
    }

    @Test
    void theOutboxCountsALargeFrameByItsBytes() {
        // COLLAB-10: three bytes a character made two snapshots of 11 million ASCII characters 66 MB, past the 64 MiB
        // outbox, and the connection was closed as "not reading".
        assertEquals(11_000_000L, StreamLink.cost("a".repeat(11_000_000)));
        assertEquals(33_000_000L, StreamLink.cost("\u4e2d".repeat(11_000_000)));
        assertTrue(2 * StreamLink.cost("a".repeat(11_000_000)) < StreamLink.MAX_QUEUED);
    }
}
