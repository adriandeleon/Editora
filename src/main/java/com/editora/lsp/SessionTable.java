package com.editora.lsp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

import org.jspecify.annotations.Nullable;

/**
 * One window's record of its language-server sessions: which session serves each root and each open document, the
 * roots that joined a session as workspace folders, this window's client on each, the sessions it stopped itself,
 * the debug leases that keep a session from being evicted, the document loans (which do not: an idle session is
 * evicted with its loans), and the idle evictions pending.
 *
 * <p>These were a dozen maps on {@link LspManager}, changed from the FX, start and process-exit threads and kept
 * consistent only by the order of the statements around them. A crash racing {@code openDocument} left a document
 * on a dead server (L7), and a teardown left loans, leases and timers behind, so a loan could hand back a disposed
 * session (L14). Here every change is one of a few operations, each atomic (synchronized on the table), and
 * {@link #drop} removes every trace of a session in one step. Reads go through the unmodifiable, concurrent views
 * ({@link #roots()}, {@link #documents()}, {@link #aliases()}) without the lock.
 *
 * <p>Not here, and why: the cross-window registry of shared Java servers and the static map of exits still under way
 * are per process, not per window; the jdtls workspace claims outlive the session until its process has exited
 * ({@link JdtlsWorkspaces}). {@link LspManager} clears those next to its call of {@link #drop}.
 */
final class SessionTable {

    /** A document lent to a session for requests no editor tab asked (see {@link LspManager#lendDocument}). */
    record Loan(LanguageServerSession session, int count, Object opener, boolean heldElsewhere) {}

    /** What {@link #drop} found: whether {@code key} held the session, and whether this window had ended it. */
    record Dropped(boolean heldAtKey, boolean endedHere, Map<String, Loan> loans) {}

    /** A document's binding: its session and the session key of the root it was opened under. */
    record Binding(LanguageServerSession session, @Nullable String folderKey) {}

    private record Eviction(LanguageServerSession session, ScheduledFuture<?> timer) {}

    private final Map<String, LanguageServerSession> byRoot = new ConcurrentHashMap<>();
    private final Map<String, LanguageServerSession> byDoc = new ConcurrentHashMap<>();
    private final Map<String, LanguageServerSession> aliases = new ConcurrentHashMap<>();
    private final Map<String, String> docFolderKeys = new ConcurrentHashMap<>();
    private final Map<LanguageServerSession, LanguageServerSession.Client> clientOf = new ConcurrentHashMap<>();
    private final Set<LanguageServerSession> endedHere = ConcurrentHashMap.newKeySet();
    private final Map<LanguageServerSession, Integer> retained = new ConcurrentHashMap<>();
    private final Map<String, Loan> lent = new ConcurrentHashMap<>();
    private final Map<String, Eviction> evictions = new ConcurrentHashMap<>();

    private final Map<String, LanguageServerSession> rootsView = Collections.unmodifiableMap(byRoot);
    private final Map<String, LanguageServerSession> documentsView = Collections.unmodifiableMap(byDoc);
    private final Map<String, LanguageServerSession> aliasesView = Collections.unmodifiableMap(aliases);

    // --- Reads (no lock: concurrent maps) ---------------------------------------------------------

    /** Session key → the session started for that (server, root). Read-only. */
    Map<String, LanguageServerSession> roots() {
        return rootsView;
    }

    /** Document key → the session it is open on in an editor. Read-only. */
    Map<String, LanguageServerSession> documents() {
        return documentsView;
    }

    /** Session key of a root that joined another root's session as a workspace folder → that session. Read-only. */
    Map<String, LanguageServerSession> aliases() {
        return aliasesView;
    }

    /** This window's client on {@code session}, or null. */
    LanguageServerSession.@Nullable Client clientOf(LanguageServerSession session) {
        return clientOf.get(session);
    }

    /** Whether a debug session holds {@code session} (see {@link #retain}). */
    boolean isRetained(LanguageServerSession session) {
        return retained.containsKey(session);
    }

    /** The loan of {@code key}, a document URI, or null. */
    @Nullable
    Loan loan(String key) {
        return lent.get(key);
    }

    /** The live session {@code key}, a document URI, is lent to, or null: a loan never hands back an ended one. */
    @Nullable
    LanguageServerSession lentTo(String key) {
        Loan loan = lent.get(key);
        return loan == null || loan.session().ended() ? null : loan.session();
    }

    /** Whether an idle eviction is pending for session key {@code key}. */
    boolean evictionPending(String key) {
        return evictions.containsKey(key);
    }

    /**
     * The session serving document {@code key}: the one an editor opened it on, else the one it is lent to. Never a
     * session that died or was disposed.
     */
    @Nullable
    LanguageServerSession sessionFor(String key) {
        LanguageServerSession open = byDoc.get(key);
        if (open != null && !open.ended()) {
            return open;
        }
        return lent.isEmpty() ? null : lentTo(key);
    }

    /** The session key {@link #roots()} holds {@code session} under, or null (it was dropped). */
    @Nullable
    String keyOf(LanguageServerSession session) {
        for (var e : byRoot.entrySet()) {
            if (e.getValue() == session) {
                return e.getKey();
            }
        }
        return null;
    }

    /**
     * Whether {@code session} has an open document under the root of session key {@code key}: one opened under it (a
     * document with no folder key counts as its first root's, {@code primary}). O(documents).
     */
    boolean servesDocumentsUnder(LanguageServerSession session, String key, String primary) {
        for (Map.Entry<String, LanguageServerSession> e : byDoc.entrySet()) {
            if (e.getValue() == session && key.equals(docFolderKeys.getOrDefault(e.getKey(), primary))) {
                return true;
            }
        }
        return false;
    }

    /** The documents open on {@code session} in an editor. */
    List<String> documentsOf(LanguageServerSession session) {
        List<String> out = new ArrayList<>();
        byDoc.forEach((uri, s) -> {
            if (s == session) {
                out.add(uri);
            }
        });
        return out;
    }

    // --- Operations (each atomic) -----------------------------------------------------------------

    /**
     * The session serving {@code key}'s root: its own, or the one it joined as a workspace folder; else null. A
     * joined entry whose session stopped or left {@link #roots()} is stale, and goes.
     */
    synchronized @Nullable LanguageServerSession sessionAt(String key) {
        LanguageServerSession own = byRoot.get(key);
        if (own != null) {
            return own;
        }
        LanguageServerSession joined = aliases.get(key);
        if (joined == null) {
            return null;
        }
        if (joined.isDisposed() || !byRoot.containsValue(joined)) {
            aliases.remove(key, joined); // its server stopped meanwhile
            return null;
        }
        return joined;
    }

    /**
     * Registers {@code session} under {@code key} with this window's {@code client} on it, unless another session
     * holds the key already. Returns the session that holds it now: {@code session}, or that other one.
     */
    synchronized LanguageServerSession register(
            String key, LanguageServerSession session, LanguageServerSession.Client client) {
        LanguageServerSession prev = byRoot.putIfAbsent(key, session);
        if (prev != null && prev != session) {
            return prev;
        }
        clientOf.put(session, client);
        return session;
    }

    /** Records that the root of session key {@code key} joined {@code session} as one more workspace folder. */
    synchronized void join(String key, LanguageServerSession session) {
        aliases.put(key, session);
    }

    /** The root of session key {@code key} left {@code session}'s workspace (the session serves other roots). */
    synchronized void leave(String key, LanguageServerSession session) {
        aliases.remove(key, session);
    }

    /**
     * Binds document {@code uri} to {@code session}, opened under the root of session key {@code folderKey}. Refused
     * (false) when the session has died or been disposed, or is no longer this window's: a document must never be
     * left on a session that {@link #drop} has already cleared (L7).
     */
    synchronized boolean bindDocument(String uri, LanguageServerSession session, String folderKey) {
        if (session.ended() || !(byRoot.containsValue(session) || aliases.containsValue(session))) {
            return false;
        }
        docFolderKeys.put(uri, folderKey);
        byDoc.put(uri, session);
        return true;
    }

    /** Unbinds document {@code uri}: what it was open on, or null. */
    synchronized @Nullable Binding unbindDocument(String uri) {
        LanguageServerSession s = byDoc.remove(uri);
        String folderKey = docFolderKeys.remove(uri);
        return s == null ? null : new Binding(s, folderKey);
    }

    /** Unbinds document {@code uri} if it is open on {@code session}. */
    synchronized void unbindDocument(String uri, LanguageServerSession session) {
        if (byDoc.remove(uri, session)) {
            docFolderKeys.remove(uri);
        }
    }

    /** Remembers that this window ended {@code session} itself, so its drop is not taken for another window's. */
    void markEndedHere(LanguageServerSession session) {
        endedHere.add(session);
    }

    /**
     * Removes every trace of {@code session}: the root keys and folders it served, its documents, this window's
     * client on it, its debug leases and loans, and its pending evictions (cancelled). Idempotent.
     */
    synchronized Dropped drop(String key, LanguageServerSession session) {
        boolean heldAtKey = byRoot.remove(key, session);
        byRoot.values().removeIf(s -> s == session);
        aliases.values().removeIf(s -> s == session);
        for (var it = byDoc.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue() == session) {
                docFolderKeys.remove(e.getKey());
                it.remove();
            }
        }
        clientOf.remove(session);
        boolean wasEndedHere = endedHere.remove(session);
        retained.remove(session);
        Map<String, Loan> loans = new HashMap<>();
        for (var it = lent.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().session() == session) {
                loans.put(e.getKey(), e.getValue());
                it.remove();
            }
        }
        for (var it = evictions.values().iterator(); it.hasNext(); ) {
            Eviction e = it.next();
            if (e.session() == session) {
                e.timer().cancel(false);
                it.remove();
            }
        }
        return new Dropped(heldAtKey, wasEndedHere, Map.copyOf(loans));
    }

    /**
     * Takes every loan out (before {@link #clear}), for the caller to settle: the handles that end them later find
     * nothing, so what they would have done — {@code didClose} on a server that runs on, the loan's diagnostics
     * forgotten — is the caller's to do now.
     */
    synchronized Map<String, Loan> takeLoans() {
        Map<String, Loan> loans = Map.copyOf(lent);
        lent.clear();
        return loans;
    }

    /**
     * Forgets every session at once (a window stops or restarts all its servers) and cancels every pending eviction.
     * Returns what {@link #roots()} held, by key.
     */
    synchronized Map<String, LanguageServerSession> clear() {
        Map<String, LanguageServerSession> was = new HashMap<>(byRoot);
        byRoot.clear();
        byDoc.clear();
        aliases.clear();
        docFolderKeys.clear();
        clientOf.clear();
        endedHere.clear();
        retained.clear();
        lent.clear();
        evictions.values().forEach(e -> e.timer().cancel(false));
        evictions.clear();
        return was;
    }

    /** Takes a debug lease on {@code session} (see {@link LspManager#retain}). */
    synchronized void retain(LanguageServerSession session) {
        retained.merge(session, 1, Integer::sum);
    }

    /** Gives back one lease {@link #retain} took. */
    synchronized void release(LanguageServerSession session) {
        retained.computeIfPresent(session, (k, n) -> n > 1 ? n - 1 : null);
    }

    /**
     * Lends document {@code key} to {@code session}: one more hold on an earlier loan to the same session, else a new
     * loan ({@code heldElsewhere}: another window's editor holds the document on it). Returns the loan now held, or
     * null when the session has ended or is not this window's (nothing is lent).
     */
    synchronized @Nullable Loan lend(String key, LanguageServerSession session, boolean heldElsewhere) {
        if (session.ended() || !byRoot.containsValue(session)) {
            return null;
        }
        Loan earlier = lent.get(key);
        Loan now = earlier != null && earlier.session() == session
                ? new Loan(session, earlier.count() + 1, earlier.opener(), earlier.heldElsewhere())
                : new Loan(session, 1, new Object(), heldElsewhere);
        lent.put(key, now);
        return now;
    }

    /**
     * Ends one hold on {@code key}'s loan to {@code session}. Returns the loan when that was its last hold (the
     * caller closes the document), else null: more holds remain, or the loan is gone already.
     */
    synchronized @Nullable Loan endLoan(String key, LanguageServerSession session) {
        Loan held = lent.get(key);
        if (held == null || held.session() != session) {
            return null;
        }
        if (held.count() > 1) {
            lent.put(key, new Loan(session, held.count() - 1, held.opener(), held.heldElsewhere()));
            return null;
        }
        lent.remove(key);
        return held;
    }

    /**
     * Arms {@code timer}, the idle eviction of {@code session}'s root of session key {@code key}, cancelling the one
     * it replaces. Refused (the timer cancelled) once the session has been dropped.
     */
    synchronized void armEviction(String key, LanguageServerSession session, ScheduledFuture<?> timer) {
        if (keyOf(session) == null) {
            timer.cancel(false);
            return;
        }
        Eviction prev = evictions.put(key, new Eviction(session, timer));
        if (prev != null) {
            prev.timer().cancel(false);
        }
    }

    /** Cancels the pending idle eviction of session key {@code key}, if any. */
    synchronized void cancelEviction(String key) {
        Eviction e = evictions.remove(key);
        if (e != null) {
            e.timer().cancel(false);
        }
    }

    /** A pending idle eviction: its session, and how long until its timer fires. */
    record PendingEviction(LanguageServerSession session, long delayNanos) {}

    /** The idle evictions pending, by session key: which servers this window has let go of, oldest first to fire. */
    synchronized Map<String, PendingEviction> pendingEvictions() {
        Map<String, PendingEviction> out = new HashMap<>();
        evictions.forEach((key, e) -> out.put(
                key, new PendingEviction(e.session(), e.timer().getDelay(java.util.concurrent.TimeUnit.NANOSECONDS))));
        return out;
    }

    /** An eviction timer of session key {@code key} fired: it is no longer pending (a newer one is not cancelled). */
    synchronized void evictionFired(String key) {
        evictions.remove(key);
    }

    /** TEST SEAM — whether nothing of any session is left here: every map empty. */
    synchronized boolean isEmptyForTest() {
        return byRoot.isEmpty()
                && byDoc.isEmpty()
                && aliases.isEmpty()
                && docFolderKeys.isEmpty()
                && clientOf.isEmpty()
                && endedHere.isEmpty()
                && retained.isEmpty()
                && lent.isEmpty()
                && evictions.isEmpty();
    }
}
