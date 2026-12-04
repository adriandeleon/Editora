package com.editora.collab;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * The host's outstanding invitation tokens: each one random (128 bits), good for one join, and only until it
 * expires. A token is spent the moment a guest presents it, admitted or not, so a link that leaked cannot be
 * tried again. Thread-safe: the server's connection threads redeem while the FX thread issues.
 */
public final class InviteBook {

    /** How long an invitation stays good. */
    public static final Duration LIFETIME = Duration.ofMinutes(10);

    private final SecureRandom random = new SecureRandom();
    private final LongSupplier clock;
    private final Map<String, Long> expiresAt = new HashMap<>();

    /** @param clock milliseconds */
    public InviteBook(LongSupplier clock) {
        this.clock = clock;
    }

    /** A fresh token, good once, for {@link #LIFETIME}. */
    public synchronized String issue() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        expiresAt.put(token, clock.getAsLong() + LIFETIME.toMillis());
        return token;
    }

    /** Spends {@code token}: true if it was issued, not spent and not expired. */
    public synchronized boolean redeem(String token) {
        Long until = expiresAt.remove(token);
        expiresAt.values().removeIf(t -> t < clock.getAsLong()); // and forget the expired ones
        return until != null && clock.getAsLong() <= until;
    }

    /** Spends every token (sharing stopped). */
    public synchronized void revokeAll() {
        expiresAt.clear();
    }
}
