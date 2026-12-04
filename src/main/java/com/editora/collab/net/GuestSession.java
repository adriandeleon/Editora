package com.editora.collab.net;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.collab.Handshake;
import com.editora.collab.Invite;
import com.editora.collab.Resumable;
import org.jspecify.annotations.Nullable;

/**
 * A guest's connection to a host over the network: the first join, and coming back after the connection drops.
 *
 * <p>{@link #join()} connects with the invitation (blocking: call it off the FX thread). Once the application has
 * built its session on the link (a {@link Resumable}: the shared project's {@code GuestShare}), {@link #reconnect}
 * keeps it going: when the session reports the connection gone, this tries again — after 1, 2, 4, 8 and then every 15 seconds, for up to
 * {@link #GIVE_UP_MILLIS} — with the resume secret and the same key, and hands the new link to the session, which
 * takes each of its documents back. A refusal, or the time running out, ends the session for this guest.
 */
public final class GuestSession {

    private static final Logger LOG = Logger.getLogger(GuestSession.class.getName());

    /** How long to keep trying to reconnect. */
    static final long GIVE_UP_MILLIS = 120_000;

    private static final List<Long> BACKOFF = List.of(1_000L, 2_000L, 4_000L, 8_000L, 15_000L);

    private final Invite invite;
    private final Route route;
    private final String name;
    private final KeySigner signer;
    private final Executor owner;
    private final AtomicBoolean reconnecting = new AtomicBoolean();
    private volatile Handshake.@Nullable Welcome welcome;
    private volatile boolean left;
    /** Pauses between attempts; replaced in tests. */
    volatile Sleeper sleeper = millis -> TimeUnit.MILLISECONDS.sleep(millis);

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    /**
     * How a guest reaches the host, asked again for every attempt: the invitation itself, or — through an SSH host —
     * a forward to it made (or made again, after the SSH connection dropped) for the attempt. Blocking.
     */
    @FunctionalInterface
    public interface Route {
        Invite dial() throws IOException;
    }

    public GuestSession(Invite invite, String name, KeySigner signer, Executor owner) {
        this(invite, () -> invite, name, signer, owner);
    }

    /** As above, reaching the host by {@code route}. */
    public GuestSession(Invite invite, Route route, String name, KeySigner signer, Executor owner) {
        this.invite = invite;
        this.route = route;
        this.name = name;
        this.signer = signer;
        this.owner = owner;
    }

    public Invite invite() {
        return invite;
    }

    /** Joins with the invitation's token. Blocking. */
    public CollabConnector.Joined join() throws IOException {
        CollabConnector.Joined joined = CollabConnector.connect(route.dial(), name, signer, null, owner);
        welcome = joined.welcome();
        return joined;
    }

    /**
     * Starts trying to come back, as {@code endpoint} (the session) lost its connection; {@code status} hears each attempt's
     * outcome on the owner thread (for the status bar). Does nothing if a try is already running.
     */
    public void reconnect(Resumable endpoint, Consumer<String> status) {
        Handshake.@Nullable Welcome w = welcome;
        if (w == null || left || !reconnecting.compareAndSet(false, true)) {
            return;
        }
        Thread.ofVirtual().name("collab-reconnect").start(() -> {
            long until = System.currentTimeMillis() + GIVE_UP_MILLIS;
            int attempt = 0;
            try {
                while (!left && System.currentTimeMillis() < until) {
                    sleeper.sleep(BACKOFF.get(Math.min(attempt, BACKOFF.size() - 1)));
                    attempt++;
                    try {
                        CollabConnector.Joined back =
                                CollabConnector.connect(route.dial(), name, signer, w.resume(), owner);
                        owner.execute(() -> {
                            if (left || endpoint.isEnded()) {
                                back.link().close();
                            } else {
                                endpoint.resume(back.link());
                                status.accept("connected");
                            }
                        });
                        return;
                    } catch (CollabConnector.Refused r) {
                        LOG.info("The host would not take this guest back: " + r.reason());
                        break;
                    } catch (IOException e) {
                        LOG.log(Level.FINE, "Reconnect attempt " + attempt + " failed: " + e.getMessage());
                        owner.execute(() -> status.accept("retrying"));
                    }
                }
                owner.execute(endpoint::abandon);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                reconnecting.set(false);
            }
        });
    }

    /** This guest is leaving: no more reconnecting. */
    public void leave() {
        left = true;
        if (route instanceof AutoCloseable c) {
            try {
                c.close(); // a forward through an SSH host
            } catch (Exception e) {
                LOG.log(Level.FINE, "Closing the way to the host: " + e.getMessage());
            }
        }
    }
}
