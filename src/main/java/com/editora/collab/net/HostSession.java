package com.editora.collab.net;

import java.io.IOException;
import java.net.InetAddress;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

import com.editora.collab.AgentNames;
import com.editora.collab.Handshake;
import com.editora.collab.HostShare;
import com.editora.collab.Invite;
import com.editora.collab.InviteBook;
import org.jspecify.annotations.Nullable;

/**
 * Sharing a project, or one file, over the network: the listening {@link CollabServer}, the invitations
 * ({@link InviteBook}), who has been let in, and the {@link HostShare} their connections are handed to.
 *
 * <ul>
 *   <li>A first join needs a fresh invitation token and the host's yes ({@link Admitter}; the application asks the
 *       host, or answers at once for a key the host chose to remember).
 *   <li>A guest whose connection dropped comes back with the resume secret its welcome gave it, signed with the
 *       same key: it is let straight back in, with the same name and role, and asks again for its documents.
 *   <li>Names are made unique ("Ana", "Ana (2)") so two people never share a colour and a caret.
 * </ul>
 *
 * <p>Everything but the constructor's listening runs on the owner thread (the FX thread).
 */
public final class HostSession {

    /** A guest let in, for the Participants list and for a rejoin. */
    public record Participant(String peer, String fingerprint, boolean viewer, String resume, boolean connected) {}

    /** What the host decided about a guest knocking. */
    public enum Answer {
        EDITOR,
        VIEWER,
        REFUSE
    }

    /** A guest asking to come in, as the host is shown it. */
    public record Request(String name, String fingerprint, String publicKey) {}

    /** Decides about a guest: asks the host, or answers from the keys the host remembered. */
    @FunctionalInterface
    public interface Admitter {
        CompletableFuture<Answer> ask(Request request);
    }

    private final HostShare share;
    private final String what;
    private final String hostName;
    private final Executor owner;
    private final KeyVerifier verifier;
    private final Admitter admitter;
    private final InviteBook invites;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Participant> participants = new LinkedHashMap<>();
    /** Each participant's current connection: a stale one closing must not mark them gone. */
    private final Map<String, StreamLink> links = new LinkedHashMap<>();

    private final List<Runnable> onChange = new ArrayList<>();
    private @Nullable CollabServer server;
    private @Nullable TlsIdentity identity;
    private CollabServer.Timeouts timeouts = CollabServer.Timeouts.DEFAULT;
    private boolean stopped;

    /**
     * Shares {@code share} as {@code hostName}; {@code what} is the project's name, or for a share of one file that
     * file's document id (which a guest opens at once).
     */
    public HostSession(
            HostShare share,
            String what,
            String hostName,
            Executor owner,
            KeyVerifier verifier,
            Admitter admitter,
            LongSupplier clock) {
        this.share = share;
        this.what = what;
        this.hostName = hostName;
        this.owner = owner;
        this.verifier = verifier;
        this.admitter = admitter;
        this.invites = new InviteBook(clock);
    }

    /** Starts listening on {@code bind}:{@code port} (0: any free port). */
    public void listen(InetAddress bind, int port) throws IOException, GeneralSecurityException {
        if (server != null) {
            return;
        }
        identity = TlsIdentity.generate();
        server = new CollabServer(
                identity, bind, port, hostName, what, share.project() != null, owner, new Gate(), verifier, timeouts);
    }

    /** Shorter waits, for tests; before {@link #listen}. */
    void timeouts(CollabServer.Timeouts t) {
        timeouts = t;
    }

    /** The port listened on. */
    public int port() {
        return server == null ? 0 : server.port();
    }

    /** The address listened on; null when not listening. */
    public java.net.@Nullable InetAddress boundAddress() {
        return server == null ? null : server.boundAddress();
    }

    public HostShare share() {
        return share;
    }

    /** The host's name in the session. */
    public String hostName() {
        return hostName;
    }

    /** A fresh invitation for one guest, to {@code address} (how guests reach this machine). */
    public Invite invite(String address) {
        if (server == null || identity == null || stopped) {
            throw new IllegalStateException("not listening");
        }
        return new Invite(address, server.port(), identity.fingerprint(), invites.issue(), hostName);
    }

    /** Everyone let in, connected now or not. */
    public List<Participant> participants() {
        return List.copyOf(participants.values());
    }

    /** Runs {@code r} whenever someone comes, goes or comes back. */
    public void onChange(Runnable r) {
        onChange.add(r);
    }

    public boolean isStopped() {
        return stopped;
    }

    /** Sends {@code peer} away for good: disconnected, and its resume secret no longer takes it back. */
    public void remove(String peer) {
        participants.remove(peer);
        links.remove(peer);
        share.disconnect(peer);
        changed();
    }

    /** Stops sharing: no more joins, every guest told and disconnected. */
    public void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        invites.revokeAll();
        if (server != null) {
            server.close();
        }
        share.stop();
        changed();
    }

    private void changed() {
        for (Runnable r : List.copyOf(onChange)) {
            r.run();
        }
    }

    /**
     * A guest's name as it asked for it, made safe to show: no control or format characters (a newline, a bidi
     * override), no {@code " · "} (which would make it look like someone's AI agent, {@link AgentNames}), and at most
     * {@link AgentNames#MAX} characters; "Guest" if nothing is left.
     */
    static String cleanName(String wanted) {
        String clean = AgentNames.clean(wanted);
        return clean == null ? "Guest" : clean;
    }

    private String uniqueName(String wanted) {
        String base = wanted;
        if (base.equals(hostName)) {
            base = base + " (guest)";
        }
        String name = base;
        for (int n = 2; participants.containsKey(name); n++) {
            name = base + " (" + n + ")";
        }
        return name;
    }

    private String secret() {
        byte[] b = new byte[24];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private final class Gate implements CollabServer.Gate {

        @Override
        public CompletableFuture<CollabServer.Decision> arrived(CollabServer.Arrival a) {
            if (stopped) {
                return CompletableFuture.completedFuture(CollabServer.Decision.refuse(Handshake.REFUSED_ENDED));
            }
            if (a.resume() != null) {
                for (Participant p : participants.values()) {
                    if (p.resume().equals(a.resume()) && p.fingerprint().equals(a.fingerprint())) {
                        String role = p.viewer() ? Handshake.VIEWER : Handshake.EDITOR;
                        return CompletableFuture.completedFuture(
                                CollabServer.Decision.admit(p.peer(), role, p.resume(), true));
                    }
                }
                return CompletableFuture.completedFuture(CollabServer.Decision.refuse(Handshake.REFUSED_TOKEN));
            }
            if (a.token() == null || !invites.redeem(a.token())) {
                return CompletableFuture.completedFuture(CollabServer.Decision.refuse(Handshake.REFUSED_TOKEN));
            }
            String wanted = cleanName(a.name());
            CompletableFuture<Answer> asked = admitter.ask(new Request(wanted, a.fingerprint(), a.publicKey()));
            CompletableFuture<CollabServer.Decision> decided = asked.thenApplyAsync(
                    answer -> {
                        if (stopped || answer == Answer.REFUSE) {
                            return CollabServer.Decision.refuse(
                                    stopped ? Handshake.REFUSED_ENDED : Handshake.REFUSED_BY_HOST);
                        }
                        String peer = uniqueName(wanted);
                        boolean viewer = answer == Answer.VIEWER;
                        participants.put(peer, new Participant(peer, a.fingerprint(), viewer, secret(), false));
                        return CollabServer.Decision.admit(
                                peer,
                                viewer ? Handshake.VIEWER : Handshake.EDITOR,
                                participants.get(peer).resume(),
                                false);
                    },
                    owner);
            // The server gave up waiting (the guest was told "timeout"): the question is withdrawn, so the prompt
            // closes and a late answer neither lets anyone in nor records the key.
            decided.whenComplete((d, failure) -> {
                if (decided.isCancelled()) {
                    asked.cancel(false);
                }
            });
            return decided;
        }

        @Override
        public void admitted(CollabServer.Decision d, CollabServer.Arrival a, StreamLink link) {
            Participant p = participants.get(d.peer());
            if (stopped || p == null) {
                link.close();
                return;
            }
            participants.put(p.peer(), new Participant(p.peer(), p.fingerprint(), p.viewer(), p.resume(), true));
            links.put(p.peer(), link);
            link.onClose(() -> {
                Participant now = participants.get(p.peer());
                if (now != null && links.get(p.peer()) == link) {
                    participants.put(
                            p.peer(),
                            new Participant(now.peer(), now.fingerprint(), now.viewer(), now.resume(), false));
                    changed();
                }
            });
            share.join(p.peer(), link, p.viewer()); // a guest coming back asks again for each of its documents
            changed();
        }
    }
}
