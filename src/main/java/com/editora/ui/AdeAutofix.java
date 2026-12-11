package com.editora.ui;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

import javafx.animation.PauseTransition;

import com.editora.autofix.AutofixEvents;
import com.editora.autofix.AutofixPoll;
import com.editora.github.Forge;
import com.editora.github.PrWatchAnswer;
import com.editora.github.PrWatchMemo;
import com.editora.session.AutofixRecord;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * The ADE window's Auto-fix (docs/ade-autofix.md): it watches the pull request of every chat whose switch is on,
 * whether that chat is shown or not, and without waiting for the window's focus, since being unattended is the point.
 * One watch per chat; one {@link PauseTransition} for the watch due next ({@link AutofixPoll}); the hourly budget and
 * each forge host's wait shared by all of them. A watch stops when the switch goes off, the pull request is merged,
 * closed or gone, or the chat is archived or deleted; each stop is kept in the chat's record with its reason.
 *
 * <p>It is made the first time a switch is turned on, or when the window opens with a record whose switch is on
 * (D10): with no switch on, nothing of it runs or loads. AF2 shows what each poll found in the PR pane's status line;
 * waking the chat is AF3. FX thread.
 */
final class AdeAutofix {

    /** What Auto-fix asks of the window. */
    interface Host {
        /** The window's git and forge. */
        AdePrHost forge();

        Optional<SessionRecord> record(String id);

        /** Changes chat {@code id}'s record through the catalog chain. */
        void update(String id, UnaryOperator<SessionRecord> change);

        /** What wakes a chat: the settings' rules (AF4); a chat's own ignored checks are added to them. */
        AutofixEvents.Rules rules();
    }

    /** How one chat's watch stands, for the PR pane, the banner and the sidebar. */
    record View(
            String chatId,
            AutofixRecord.State state,
            long checkedAt,
            PrWatchAnswer.@Nullable Pr pr,
            List<AutofixEvents.Event> ready,
            long settlesAt,
            AutofixPoll.HostWait hostWait,
            @Nullable Forge forge,
            String error) {}

    /** One watched pull request. */
    private static final class Watch {
        final String chatId;
        final Path folder;
        final Forge forge;
        final @Nullable String url;
        final int number;
        final String host;
        final PrWatchMemo memo = new PrWatchMemo();
        AutofixPoll.Cadence cadence;
        AutofixEvents.Clock clock = AutofixEvents.Clock.NONE;
        PrWatchAnswer.@Nullable Pr last;
        List<AutofixEvents.Event> ready = List.of();
        long settlesAt;
        long checkedAt;
        long dueAt;
        boolean inFlight;
        boolean baseline;
        String error = "";

        Watch(String chatId, Path folder, Forge forge, @Nullable String url, int number, boolean baseline, long now) {
            this.chatId = chatId;
            this.folder = folder;
            this.forge = forge;
            this.url = url;
            this.number = number;
            this.host = hostOf(url, forge);
            this.baseline = baseline;
            this.cadence = AutofixPoll.Cadence.start(now);
            this.dueAt = now; // the first poll goes at once
        }
    }

    /** The soonest a watch whose poll failed asks again, when its host has no wait of its own. */
    static final long RETRY_MILLIS = 30_000;

    private final Host host;
    private final LongSupplier clock;
    private final Map<String, Watch> watches = new LinkedHashMap<>();
    private final Map<String, AutofixPoll.HostWait> waits = new HashMap<>();
    /** Chats turned off here whose record the catalog has not listed as off yet: not restored meanwhile. */
    private final java.util.Set<String> offHere = new java.util.HashSet<>();

    private final AutofixPoll.Budget budget = new AutofixPoll.Budget();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<String, PrWatchAnswer.Pr>> readers = new CopyOnWriteArrayList<>();
    private @Nullable PauseTransition timer;
    private long timerAt;
    private boolean disposed;
    /** Polls sent (tests and the budget's measurement). */
    private int calls;

    AdeAutofix(Host host, LongSupplier clock) {
        this.host = host;
        this.clock = clock;
    }

    /** Tells {@code listener} whenever a watch's view changed; the returned runnable stops it. */
    Runnable listen(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * Tells {@code reader} every pull request a poll read, with its chat's id, before a merge or a close stops the
     * watch: the shown chat's {@link AdePrWatch} shows it instead of asking the forge itself. The returned runnable
     * stops it.
     */
    Runnable read(BiConsumer<String, PrWatchAnswer.Pr> reader) {
        readers.add(reader);
        return () -> readers.remove(reader);
    }

    /** The pull request chat {@code id}'s watch read last, or null before its first answer. */
    PrWatchAnswer.@Nullable Pr last(String id) {
        Watch w = watches.get(id);
        return w == null ? null : w.last;
    }

    /** Asks for chat {@code id}'s pull request at once (Refresh): the cadence starts over. */
    void pollNow(String id) {
        turnEnded(id);
    }

    /** Whether chat {@code id} is watched. */
    boolean watching(String id) {
        return watches.containsKey(id);
    }

    /** How chat {@code id}'s watch stands, or null when it has none. */
    @Nullable
    View view(String id) {
        Watch w = watches.get(id);
        if (w == null) {
            return null;
        }
        AutofixRecord a = host.record(id).map(SessionRecord::autofix).orElse(null);
        AutofixRecord.State state = a == null ? AutofixRecord.State.WATCHING : a.state();
        return new View(
                id,
                state,
                w.checkedAt,
                w.last,
                w.ready,
                w.settlesAt,
                waits.getOrDefault(w.host, AutofixPoll.HostWait.NONE),
                w.forge,
                w.error);
    }

    /** How many chats are watched. */
    int size() {
        return watches.size();
    }

    /** Polls sent since the window opened. */
    int calls() {
        return calls;
    }

    /** Whether the one timer is set. */
    boolean timerRunning() {
        PauseTransition t = timer;
        return t != null && t.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }

    /** When the timer fires next (epoch milliseconds), 0 when it is not set (tests). */
    long timerAt() {
        return timerRunning() ? timerAt : 0;
    }

    /**
     * Turns chat {@code r}'s switch on for pull request {@code number} on {@code forge} at {@code url}, in
     * {@code folder}: kept in the record, and its first poll goes at once. What the pull request holds then is the
     * baseline: its comments are not news, a failing check or a conflict is ({@link AutofixEvents.Handled#baseline}).
     */
    void turnOn(SessionRecord r, Path folder, Forge forge, @Nullable String url, int number) {
        long now = clock.getAsLong();
        offHere.remove(r.id());
        host.update(
                r.id(),
                rec -> rec.withAutofix((rec.autofix() == null ? AutofixRecord.OFF : rec.autofix()).turnedOn(now)));
        watches.put(r.id(), new Watch(r.id(), folder, forge, url, number, true, now));
        reschedule();
        changed();
    }

    /**
     * Starts watching chat {@code r}, whose record says its switch is on: the window opened (a relaunch). What the
     * record says was handled stays handled, so only what is newer fires.
     */
    void restore(SessionRecord r, Path folder, Forge forge, @Nullable String url, int number) {
        if (!r.autofixOn() || watches.containsKey(r.id())) {
            return;
        }
        watches.put(r.id(), new Watch(r.id(), folder, forge, url, number, false, clock.getAsLong()));
        reschedule();
        changed();
    }

    /**
     * Turns chat {@code id}'s switch off. {@code reason} is the message key of why, kept in the record as a stop,
     * or {@code ""} when the user turned it off.
     */
    void turnOff(String id, String reason, String... args) {
        watches.remove(id);
        offHere.add(id);
        if (reason.isEmpty()) {
            host.update(
                    id,
                    rec -> rec.autofix() == null
                            ? rec
                            : rec.withAutofix(rec.autofix().turnedOff(AutofixRecord.State.WATCHING, "", List.of())));
        } else {
            host.update(
                    id,
                    rec -> rec.withAutofix((rec.autofix() == null ? AutofixRecord.OFF : rec.autofix())
                            .turnedOff(AutofixRecord.State.STOPPED, reason, List.of(args))));
        }
        reschedule();
        changed();
    }

    /** Turns every switch off ("stop everything"). */
    void turnOffAll() {
        for (String id : List.copyOf(watches.keySet())) {
            turnOff(id, "");
        }
    }

    /**
     * Chat {@code r}'s record changed: an archived chat's switch goes off (D7), and so does one switched into a mode
     * that never asks (D4); one turned off elsewhere stops.
     */
    void recordChanged(SessionRecord r) {
        if (!watches.containsKey(r.id())) {
            return;
        }
        if (r.archived()) {
            turnOff(r.id(), "ade.autofix.stopped.archived");
        } else if (AdeAutofixSwitch.bypass(r.mode())) {
            turnOff(r.id(), "ade.autofix.stopped.bypass");
        }
    }

    /**
     * The catalog listed {@code all}: a watched chat that is gone is forgotten, one that changed is checked
     * ({@link #recordChanged}), and one whose record says its switch is on but that is not watched here is restored
     * where {@code target} can tell its pull request. The catalog hears a change after a moment, so a switch turned
     * off here stays off until a listing says so too.
     */
    void listed(List<SessionRecord> all, java.util.function.Function<SessionRecord, @Nullable Target> target) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (SessionRecord r : all) {
            ids.add(r.id());
            if (!r.autofixOn()) {
                offHere.remove(r.id());
            }
        }
        offHere.retainAll(ids);
        for (String id : List.copyOf(watches.keySet())) {
            if (!ids.contains(id)) {
                forget(id);
            }
        }
        for (SessionRecord r : all) {
            if (watches.containsKey(r.id())) {
                recordChanged(r);
            } else if (r.autofixOn() && !offHere.contains(r.id()) && !r.archived()) {
                Target t = target.apply(r);
                if (t != null) {
                    restore(r, t.folder(), t.forge(), t.url(), t.number());
                }
            }
        }
    }

    /** Where a chat's pull request is: the folder its forge client runs in, the forge, its address and number. */
    record Target(Path folder, Forge forge, @Nullable String url, int number) {}

    /** Chat {@code id} was deleted: nothing of it is kept. */
    void forget(String id) {
        if (watches.remove(id) != null) {
            reschedule();
            changed();
        }
    }

    /** A turn of chat {@code id} ended: its pull request is read at once (a push may have moved it). */
    void turnEnded(String id) {
        Watch w = watches.get(id);
        if (w == null) {
            return;
        }
        long now = clock.getAsLong();
        w.cadence = AutofixPoll.Cadence.start(now);
        w.dueAt = now;
        reschedule();
    }

    /** The window closes: nothing more is asked, and nothing kept changes. */
    void dispose() {
        disposed = true;
        stopTimer();
        watches.clear();
        listeners.clear();
    }

    /** Polls every watch that is due now, then sets the timer for the next (the timer's action; tests call it). */
    void runDue() {
        if (disposed) {
            return;
        }
        long now = clock.getAsLong();
        for (Watch w : List.copyOf(watches.values())) {
            if (w.inFlight || w.dueAt > now) {
                continue;
            }
            AutofixPoll.HostWait wait = waits.getOrDefault(w.host, AutofixPoll.HostWait.NONE);
            if (wait.waiting(now)) {
                w.dueAt = wait.until();
                continue;
            }
            long allowed = budget.nextAllowed(now);
            if (allowed > now) {
                w.dueAt = allowed;
                continue;
            }
            poll(w, now);
        }
        reschedule();
    }

    private void poll(Watch w, long now) {
        w.inFlight = true;
        budget.record(now);
        calls++;
        host.forge().watch(w.folder, w.forge, w.url, w.number, w.memo, answer -> answered(w, answer));
    }

    private void answered(Watch w, PrWatchAnswer answer) {
        w.inFlight = false;
        if (disposed || watches.get(w.chatId) != w) {
            return; // turned off, or the window closed, while the call ran
        }
        long now = clock.getAsLong();
        w.checkedAt = now;
        AutofixPoll.HostWait wait = waits.getOrDefault(w.host, AutofixPoll.HostWait.NONE)
                .after(answer.outcome(), answer.resetAtMillis(), now);
        if (wait.reason() == AutofixPoll.WaitReason.NONE) {
            waits.remove(w.host);
        } else {
            waits.put(w.host, wait);
        }
        PrWatchAnswer.Pr pr = answer.pr();
        if (answer.outcome() == PrWatchAnswer.Outcome.OK && pr != null) {
            for (BiConsumer<String, PrWatchAnswer.Pr> r : readers) {
                r.accept(w.chatId, pr); // a merge may archive the chat here, which turns the switch off
            }
            if (!pr.open()) {
                // Merged or closed: the reason replaces "archived" when a reader archived the chat on the merge.
                turnOff(
                        w.chatId,
                        pr.state() == PrWatchAnswer.State.MERGED
                                ? "ade.autofix.stopped.merged"
                                : "ade.autofix.stopped.closed");
                return;
            }
            if (watches.get(w.chatId) != w) {
                return;
            }
        }
        switch (answer.outcome()) {
            case GONE -> {
                turnOff(w.chatId, "ade.autofix.stopped.gone");
                return;
            }
            case OK -> {
                if (pr == null) {
                    return;
                }
                w.error = "";
                seen(w, pr, now);
            }
            default -> {
                w.error = answer.error();
                w.dueAt = Math.max(now + RETRY_MILLIS, wait.until());
            }
        }
        reschedule();
        changed();
    }

    /** An answer with the pull request: the cadence moves on, and what is new is worked out. */
    private void seen(Watch w, PrWatchAnswer.Pr pr, long now) {
        if (w.baseline) {
            w.baseline = false;
            AutofixEvents.Handled base = AutofixEvents.Handled.baseline(pr);
            host.update(
                    w.chatId,
                    rec -> rec.autofix() == null
                            ? rec
                            : rec.withAutofix(rec.autofix()
                                    .withHandled("", List.of(), "", "", base.commentId(), base.commentAt())));
        }
        boolean changed = w.last == null || !fingerprint(w.last).equals(fingerprint(pr));
        boolean unknown = pr.mergeable() == PrWatchAnswer.Mergeable.UNKNOWN;
        w.cadence = w.cadence.after(changed && w.last != null, unknown, now);
        w.last = pr;
        AutofixRecord a = host.record(w.chatId).map(SessionRecord::autofix).orElse(AutofixRecord.OFF);
        AutofixEvents.Result r = AutofixEvents.diff(pr, handled(a), w.clock, rules(a), now);
        w.clock = r.clock();
        w.ready = r.ready();
        w.settlesAt = r.settlesAt();
        long next = now + w.cadence.delay(pr.pending(), unknown, now).toMillis();
        if (r.settlesAt() > 0) {
            next = Math.min(next, r.settlesAt());
        }
        w.dueAt = next;
    }

    /** What the chat's record says was handled. */
    static AutofixEvents.Handled handled(AutofixRecord a) {
        return new AutofixEvents.Handled(
                a.checksHead(), a.checkNames(), a.conflictHead(), a.conflictBase(), a.commentId(), a.commentAt());
    }

    private AutofixEvents.Rules rules(AutofixRecord a) {
        AutofixEvents.Rules base = host.rules();
        if (a.ignoredChecks().isEmpty()) {
            return base;
        }
        List<String> ignored = new ArrayList<>(base.ignoredChecks());
        ignored.addAll(a.ignoredChecks());
        return new AutofixEvents.Rules(base.conflicts(), base.comments(), ignored);
    }

    /** What makes two snapshots the same for the cadence: state, heads, mergeability, checks and comments. */
    static String fingerprint(PrWatchAnswer.Pr pr) {
        StringBuilder s = new StringBuilder()
                .append(pr.state())
                .append('|')
                .append(pr.head())
                .append('|')
                .append(pr.base())
                .append('|')
                .append(pr.mergeable())
                .append('|')
                .append(pr.autoMerge());
        for (PrWatchAnswer.Check c : pr.checks()) {
            s.append('|').append(c.name()).append('=').append(c.state());
        }
        for (PrWatchAnswer.Comment c : pr.comments()) {
            s.append('|').append(c.id()).append(c.resolved() ? 'r' : '-');
        }
        return s.toString();
    }

    /**
     * Sets the one timer for the watch due next, its interval stretched when all of them together would pass the
     * hourly ceiling ({@link AutofixPoll#stretch}); stops it when no watch is left.
     */
    private void reschedule() {
        if (disposed) {
            return;
        }
        long now = clock.getAsLong();
        List<Duration> planned = new ArrayList<>();
        long next = Long.MAX_VALUE;
        for (Watch w : watches.values()) {
            if (w.inFlight) {
                continue;
            }
            planned.add(Duration.ofMillis(Math.max(1_000, w.dueAt - w.checkedAt)));
        }
        double factor = AutofixPoll.stretch(planned);
        for (Watch w : watches.values()) {
            if (w.inFlight) {
                continue;
            }
            long due = w.dueAt;
            if (factor > 1 && w.checkedAt > 0 && due > now) {
                due = w.checkedAt
                        + AutofixPoll.stretched(Duration.ofMillis(due - w.checkedAt), factor)
                                .toMillis();
                w.dueAt = due;
            }
            next = Math.min(next, due);
        }
        if (next == Long.MAX_VALUE) {
            stopTimer();
            return;
        }
        if (timerRunning() && timerAt == next) {
            return;
        }
        stopTimer();
        PauseTransition t = new PauseTransition(javafx.util.Duration.millis((double) Math.max(1, next - now)));
        t.setOnFinished(e -> {
            if (timer == t) {
                timer = null;
                runDue();
            }
        });
        timer = t;
        timerAt = next;
        t.play();
    }

    private void stopTimer() {
        PauseTransition t = timer;
        timer = null;
        timerAt = 0;
        if (t != null) {
            t.stop();
        }
    }

    private void changed() {
        for (Runnable l : listeners) {
            l.run();
        }
    }

    /** The forge host a pull request's address names; the forge's own host when there is none. */
    static String hostOf(@Nullable String url, Forge forge) {
        if (url != null) {
            try {
                String h = java.net.URI.create(url.strip()).getHost();
                if (h != null && !h.isBlank()) {
                    return h.toLowerCase(java.util.Locale.ROOT);
                }
            } catch (IllegalArgumentException notAUri) {
                // the forge's own host below
            }
        }
        return forge.id();
    }
}
