package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.github.Forge;
import com.editora.github.PrViewParser;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * The shown chat's branch and pull request, for the PR pane and the banner over the transcript (docs/ade-side-panes.md,
 * "The PR pane"). It follows only the chat the window shows: another chat's pull request is never asked for. While
 * that chat has an open pull request it asks the forge again on the IDE's checks schedule ({@link AdePr#nextPollMillis}:
 * 15 s, 30 s, 1 min, 2 min, then every 5 min, starting over when something changed), and, as the IDE's status bar
 * does, a poll that comes due while the window is not focused waits for the focus to come back: nobody is looking.
 * FX thread.
 */
final class AdePrWatch {

    /** What the watch knows now. */
    record Snapshot(
            @Nullable SessionRecord record,
            @Nullable Path folder,
            AdePr.@Nullable Branch branch,
            AdePr.@Nullable Where where,
            AdePr.Status status,
            boolean reading) {

        static final Snapshot NONE = new Snapshot(null, null, null, null, AdePr.Status.NONE, false);

        /** The forge the chat's repository is on, when known. */
        @Nullable
        Forge forge() {
            AdePr.Where w = where;
            return w == null ? null : w.forge();
        }

        /** The chat's pull request number: the forge's answer, else the record's; 0 for none. */
        int number() {
            PrViewParser.PrDetail pr = status.pr();
            if (pr != null) {
                return pr.number();
            }
            SessionRecord r = record;
            return r == null ? 0 : r.prNumber();
        }
    }

    /** What the watch tells the window. */
    interface Events {
        /** The chat's worktree branch has pull request {@code number} the record does not name yet. */
        void adopt(SessionRecord record, int number, Forge forge);

        /** The chat's pull request was merged. */
        void merged(SessionRecord record);
    }

    private final AdePrHost host;
    private final BooleanSupplier focused;
    private final Events events;
    private final List<Consumer<Snapshot>> listeners = new CopyOnWriteArrayList<>();

    private Snapshot now = Snapshot.NONE;
    /** Bumped on every follow and refresh: an answer for an earlier one is dropped. */
    private int generation;

    private @Nullable PauseTransition timer;
    private boolean deferred;
    private int attempt;
    private String fingerprint = "";
    private boolean mergedSaid;
    private boolean disposed;
    /** Status calls made (tests). */
    private int statusCalls;

    /** The wait before each poll in milliseconds instead of the schedule's (tests); -1: the schedule. */
    long delayForTest = -1;

    AdePrWatch(AdePrHost host, BooleanSupplier focused, Events events) {
        this.host = host;
        this.focused = focused;
        this.events = events;
    }

    /** Tells {@code listener} each new snapshot (now, too); the returned runnable stops it. */
    Runnable listen(Consumer<Snapshot> listener) {
        listeners.add(listener);
        listener.accept(now);
        return () -> listeners.remove(listener);
    }

    Snapshot now() {
        return now;
    }

    /** Follows {@code record}, which works in {@code folder}; null: no chat is shown, and nothing is asked. */
    void follow(@Nullable SessionRecord record, @Nullable Path folder) {
        SessionRecord was = now.record();
        if (record != null && was != null && record.id().equals(was.id()) && Objects.equals(folder, now.folder())) {
            recordChanged(record);
            return;
        }
        stop();
        generation++;
        mergedSaid = false;
        if (disposed || record == null || folder == null) {
            publish(
                    record == null
                            ? Snapshot.NONE
                            : new Snapshot(record, folder, null, null, AdePr.Status.NONE, false));
            return;
        }
        publish(new Snapshot(record, folder, null, null, AdePr.Status.NONE, true));
        read(true);
    }

    /** The shown chat's record changed in the catalog: kept, and read again when its pull request changed. */
    void recordChanged(SessionRecord record) {
        SessionRecord was = now.record();
        if (was == null || !was.id().equals(record.id())) {
            return;
        }
        PrViewParser.PrDetail shown = now.status().pr();
        publish(new Snapshot(record, now.folder(), now.branch(), now.where(), now.status(), now.reading()));
        boolean newPr = record.prNumber() != was.prNumber() && (shown == null || shown.number() != record.prNumber());
        if (newPr || !Objects.equals(record.branch(), was.branch())) {
            refresh();
        }
    }

    /** Reads everything again (a turn ended, Refresh, a pull request was opened); the poll starts over. */
    void refresh() {
        Snapshot s = now;
        if (disposed || s.record() == null || s.folder() == null) {
            return;
        }
        stop();
        generation++;
        publish(new Snapshot(s.record(), s.folder(), s.branch(), s.where(), s.status(), true));
        read(true);
    }

    /** The window's focus changed: a poll that came due while it was away runs now. */
    void focusChanged() {
        if (deferred && focused.getAsBoolean()) {
            deferred = false;
            poll();
        }
    }

    /** The window closed: nothing more is asked. */
    void dispose() {
        disposed = true;
        stop();
        generation++;
        listeners.clear();
    }

    /** Whether a poll is scheduled or waiting for the focus (tests). */
    boolean polling() {
        PauseTransition t = timer;
        return deferred || (t != null && t.getStatus() == javafx.animation.Animation.Status.RUNNING);
    }

    /** Whether a poll came due while the window was away (tests). */
    boolean deferred() {
        return deferred;
    }

    int statusCalls() {
        return statusCalls;
    }

    private void read(boolean threads) {
        int gen = generation;
        SessionRecord record = Objects.requireNonNull(now.record());
        Path folder = Objects.requireNonNull(now.folder());
        attempt = 0;
        fingerprint = "";
        host.branch(folder, record.branch(), record.baseBranch(), b -> {
            if (gen == generation) {
                Snapshot s = now;
                publish(new Snapshot(s.record(), s.folder(), b, s.where(), s.status(), s.reading()));
            }
        });
        host.where(folder, w -> {
            if (gen != generation) {
                return;
            }
            Snapshot s = now;
            SessionRecord r = Objects.requireNonNull(s.record());
            boolean ask = w.ready() && (r.prNumber() > 0 || r.branch() != null);
            publish(new Snapshot(r, s.folder(), s.branch(), w, ask ? s.status() : AdePr.Status.NONE, ask));
            if (ask) {
                status(gen, threads);
            }
        });
    }

    private void status(int gen, boolean threads) {
        Snapshot s = now;
        Forge forge = s.forge();
        SessionRecord record = s.record();
        Path folder = s.folder();
        if (forge == null || record == null || folder == null) {
            return;
        }
        statusCalls++;
        host.status(folder, forge, record.prNumber(), threads, answer -> {
            if (gen != generation) {
                return;
            }
            answered(gen, forge, answer, threads);
        });
    }

    private void answered(int gen, Forge forge, AdePr.Status answer, boolean threads) {
        Snapshot s = now;
        SessionRecord record = Objects.requireNonNull(s.record());
        AdePr.Status was = s.status();
        AdePr.Status shown = answer;
        PrViewParser.PrDetail old = was.pr();
        if (!answer.error().isEmpty() && old != null) {
            // A failed lookup is not "no pull request": what was shown stays, with why it could not be read again.
            shown = new AdePr.Status(old, was.runs(), was.threads(), answer.error());
        } else if (!threads
                && answer.pr() != null
                && old != null
                && old.number() == answer.pr().number()) {
            shown = new AdePr.Status(answer.pr(), answer.runs(), was.threads(), answer.error());
        }
        PrViewParser.PrDetail found = shown.pr();
        if (found != null && record.prNumber() == 0 && !mayAdopt(found)) {
            // With no pull request of its own yet, the chat's branch may be a reused name (a new chat titled as an
            // old one): `gh pr view` answers the old one's merged or closed pull request. It is not this chat's, so it
            // is neither shown, adopted, nor archived on (ADE full review 2026-12-10, W2).
            shown = new AdePr.Status(null, List.of(), List.of(), shown.error());
        }
        publish(new Snapshot(record, s.folder(), s.branch(), s.where(), shown, false));
        PrViewParser.PrDetail pr = shown.pr();
        if (pr != null && record.prNumber() == 0 && pr.number() > 0) {
            events.adopt(record, pr.number(), forge);
        }
        if (AdePr.merged(pr) && !mergedSaid) {
            mergedSaid = true;
            events.merged(record);
        }
        String fp = shown.fingerprint();
        attempt = fp.equals(fingerprint) ? attempt + 1 : 0;
        fingerprint = fp;
        schedule(gen, shown);
    }

    /**
     * Whether a chat with no pull request in its record takes {@code pr}, the one its branch has, as its own: only one
     * still open (or a draft). A merged or closed one was an earlier chat's, on a branch name used again (W2). Pure.
     */
    static boolean mayAdopt(PrViewParser.PrDetail pr) {
        String state = pr.state() == null ? "" : pr.state().strip();
        return !"MERGED".equalsIgnoreCase(state) && !"CLOSED".equalsIgnoreCase(state);
    }

    private void schedule(int gen, AdePr.Status s) {
        long millis = AdePr.nextPollMillis(s, attempt);
        if (millis < 0 || disposed) {
            return;
        }
        PauseTransition t =
                new PauseTransition(Duration.millis((double) Math.max(1, delayForTest >= 0 ? delayForTest : millis)));
        t.setOnFinished(e -> {
            if (gen != generation) {
                return;
            }
            if (focused.getAsBoolean()) {
                poll();
            } else {
                deferred = true; // nobody is looking: it waits for the focus, as the IDE's checks poll does
            }
        });
        timer = t;
        t.play();
    }

    private void poll() {
        if (disposed || now.record() == null) {
            return;
        }
        status(generation, false);
    }

    private void stop() {
        PauseTransition t = timer;
        timer = null;
        if (t != null) {
            t.stop();
        }
        deferred = false;
    }

    private void publish(Snapshot s) {
        now = s;
        for (Consumer<Snapshot> l : listeners) {
            l.accept(s);
        }
    }
}
