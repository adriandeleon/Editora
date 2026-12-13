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

import com.editora.autofix.AutofixCheck;
import com.editora.autofix.AutofixEvents;
import com.editora.autofix.AutofixGate;
import com.editora.autofix.AutofixPoll;
import com.editora.autofix.AutofixPrompt;
import com.editora.github.Forge;
import com.editora.github.PrWatchAnswer;
import com.editora.github.PrWatchMemo;
import com.editora.session.AutofixRecord;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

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

        /** What wakes a chat: the settings' rules; a chat's own ignored checks are added to them. */
        AutofixEvents.Rules rules();

        /** The caps: the settings' turns per hour and stop-after count (D6). */
        default AutofixGate.Caps caps() {
            return AutofixGate.Caps.DEFAULT;
        }

        /** How chat {@code id} stands for a turn now; null when this window cannot run one (it is gone). */
        @Nullable
        ChatNow chatNow(String id);

        /**
         * Starts an Auto-fix turn on chat {@code id} with {@code prompt} ({@link AdeChatLifecycle#autofix}), its card
         * headed by {@code about} (the pull request and what woke it); false when it cannot start now.
         */
        boolean fire(String id, String prompt, String about);

        /**
         * Tells the user what Auto-fix did by itself for chat {@code id}: {@code text} is what happened (for a stop,
         * its reason), for the notification and, after a turn or at a stop, the result line in the chat.
         */
        void notice(String id, Notice kind, String text);

        /** {@code text} with its secrets hidden, before a log goes in a prompt ({@code SecretRedactor}). */
        String redact(String text);
    }

    /**
     * Chat facts the gate needs from the window ({@link AutofixGate.Chat} without the folder's).
     *
     * @param busy a turn runs, or a prompt of the user's waits to be sent
     * @param waitingOnUser a permission request or a question waits
     * @param released its agent is not running here (released while idle, or never opened)
     * @param liveCapFull every live external agent slot is held by a busy chat
     */
    record ChatNow(boolean busy, boolean waitingOnUser, boolean released, boolean liveCapFull) {}

    /** What Auto-fix tells the user about (Settings' {@code adeNotifyAutofix}, and {@code ...Started} for STARTED). */
    enum Notice {
        /** An Auto-fix turn started. */
        STARTED,
        /** The turn pushed a fix. */
        PUSHED,
        /** The turn ended with no push. */
        NO_CHANGE,
        /** Waiting on the user: uncommitted changes, or the folder on another branch. */
        HELD,
        /** The hourly cap was reached. */
        PAUSED,
        /** Auto-fix turned itself off. */
        STOPPED,
        /** The forge's rate limit holds every watch for more than an hour. */
        LONG_WAIT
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
        /** A gate decision, the folder read or the prompt's logs are under way: nothing else starts meanwhile. */
        boolean acting;
        /** The user said Fix anyway for the dirty worktree: the next fire goes ahead, once. */
        boolean fixAnyway;
        /** The pull request before the Auto-fix turn that runs or ended last: the check after it compares. */
        PrWatchAnswer.@Nullable Pr before;
        /** An Auto-fix turn ended: the next answer is checked against {@link #before}. */
        boolean checkAfter;
        /** Auto-fix turns in a row that ended in the agent's error. */
        int failedTurns;
        /** The base of the conflict the last Auto-fix turn was asked to merge, {@code ""} for none. */
        String mergedConflictBase = "";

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
    /** Auto-fix turns started (tests). */
    private int fires;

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
        guard(r.id(), true);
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
        guard(r.id(), true);
        reschedule();
        changed();
    }

    /**
     * Turns chat {@code id}'s switch off. {@code reason} is the message key of why, kept in the record as a stop,
     * or {@code ""} when the user turned it off.
     */
    void turnOff(String id, String reason, String... args) {
        watches.remove(id);
        guard(id, false);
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
            guard(id, false);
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
        for (String id : watches.keySet()) {
            guard(id, false);
        }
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
        AutofixPoll.HostWait was = waits.get(w.host);
        if (wait.reason() == AutofixPoll.WaitReason.NONE) {
            waits.remove(w.host);
        } else {
            waits.put(w.host, wait);
            if (wait.reason() == AutofixPoll.WaitReason.RATE_LIMIT
                    && wait.until() - now > AutofixGate.HOUR
                    && (was == null || was.reason() != AutofixPoll.WaitReason.RATE_LIMIT)) {
                host.notice(
                        w.chatId,
                        Notice.LONG_WAIT,
                        tr("ade.autofix.status.rateLimit", w.forge.displayName(), AdeAutofixSwitch.time(wait.until())));
            }
        }
        PrWatchAnswer.Pr pr = answer.pr();
        if (answer.outcome() == PrWatchAnswer.Outcome.OK && pr != null && w.checkAfter && checkAfterTurn(w, pr)) {
            return; // the turn broke a rule: stopped
        }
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
        passedAgain(w, a, pr);
        if (w.ready.isEmpty()) {
            if (a.on() && a.state() != AutofixRecord.State.WATCHING && a.state() != AutofixRecord.State.STOPPED) {
                state(w.chatId, AutofixRecord.State.WATCHING, ""); // nothing left to do: fixed meanwhile
            }
        } else {
            consider(w);
        }
    }

    /**
     * The check that failed on the heads Auto-fix pushed passes on this one: the same-failure count starts over.
     */
    private void passedAgain(Watch w, AutofixRecord a, PrWatchAnswer.Pr pr) {
        if (a.sameFailureName().isEmpty()) {
            return;
        }
        for (PrWatchAnswer.Check c : pr.checks()) {
            if (c.name().equals(a.sameFailureName()) && c.state() == PrWatchAnswer.CheckState.PASS) {
                host.update(
                        w.chatId,
                        rec -> rec.autofix() == null
                                ? rec
                                : rec.withAutofix(
                                        rec.autofix().withTurns(rec.autofix().turns(), "", 0)));
                return;
            }
        }
    }

    // --- waking (AF3) -------------------------------------------------------------------------------

    /**
     * Chat {@code id}'s user said Fix anyway: its uncommitted changes do not hold the next turn, which is told which
     * files they are and to commit only what the fix needs (D7).
     */
    void fixAnyway(String id) {
        Watch w = watches.get(id);
        if (w == null) {
            return;
        }
        w.fixAnyway = true;
        consider(w);
    }

    /**
     * Events are ready for {@code w}: the gate decides with what the window says of the chat and, unless it is busy,
     * what git says of its folder; a fire then reads the failing checks' logs and the conflicted files, builds the
     * prompt and starts the turn.
     */
    private void consider(Watch w) {
        if (w.acting || w.ready.isEmpty() || w.last == null || disposed) {
            return;
        }
        ChatNow c = host.chatNow(w.chatId);
        if (c == null) {
            return;
        }
        if (c.busy() || c.waitingOnUser()) {
            state(w.chatId, AutofixRecord.State.WAITING, "ade.autofix.waiting.turn"); // its turn's end polls again
            return;
        }
        w.acting = true;
        host.forge().worktree(w.folder, wt -> {
            w.acting = false;
            if (!disposed && watches.get(w.chatId) == w) {
                decide(w, wt);
            }
        });
    }

    private void decide(Watch w, AdePrHost.Worktree wt) {
        PrWatchAnswer.Pr pr = w.last;
        ChatNow c = host.chatNow(w.chatId);
        SessionRecord rec = host.record(w.chatId).orElse(null);
        if (pr == null || c == null || rec == null || w.ready.isEmpty()) {
            return;
        }
        AutofixRecord a = rec.autofix() == null ? AutofixRecord.OFF : rec.autofix();
        long now = clock.getAsLong();
        AutofixGate.Decision d = AutofixGate.decide(
                new AutofixGate.Chat(
                        rec.archived(),
                        c.busy(),
                        c.waitingOnUser(),
                        c.released(),
                        c.liveCapFull(),
                        !wt.dirty().isEmpty(),
                        w.fixAnyway,
                        wt.branch(),
                        pr.headBranch()),
                w.ready,
                history(w, a),
                host.caps(),
                now);
        switch (d.kind()) {
            case STOP -> stop(w.chatId, d.reason(), d.args().toArray(String[]::new));
            case WAIT ->
                state(
                        w.chatId,
                        AutofixRecord.State.WAITING,
                        d.reason(),
                        d.args().toArray(String[]::new));
            case HOLD ->
                state(w.chatId, AutofixRecord.State.HELD, d.reason(), d.args().toArray(String[]::new));
            case PAUSE -> {
                state(
                        w.chatId,
                        AutofixRecord.State.PAUSED,
                        d.reason(),
                        d.args().get(0),
                        AdeAutofixSwitch.time(d.until()));
                w.dueAt = Math.max(w.dueAt, d.until()); // asks again once the oldest turn leaves the hour
                reschedule();
            }
            case FIRE -> gather(w, List.copyOf(w.ready), w.fixAnyway ? wt.dirty() : List.of());
        }
    }

    /** What the record and the watch say Auto-fix did before, for the gate. */
    private static AutofixGate.History history(Watch w, AutofixRecord a) {
        return new AutofixGate.History(
                a.turns(), a.sameFailureName(), a.sameFailureCount(), w.failedTurns, w.mergedConflictBase);
    }

    /** Reads the failing checks' logs (one at a time, at most {@link AutofixPrompt#MAX_LOGS}), then the conflicts. */
    private void gather(Watch w, List<AutofixEvents.Event> events, List<String> dirty) {
        List<PrWatchAnswer.Check> failed = new ArrayList<>();
        AutofixEvents.Conflict conflict = null;
        for (AutofixEvents.Event e : events) {
            if (e instanceof AutofixEvents.ChecksFailed f) {
                failed.addAll(f.failed());
            } else if (e instanceof AutofixEvents.Conflict k) {
                conflict = k;
            }
        }
        if (failed.size() > AutofixPrompt.MAX_LOGS) {
            failed = failed.subList(0, AutofixPrompt.MAX_LOGS);
        }
        w.acting = true;
        Map<String, String> logs = new LinkedHashMap<>();
        AutofixEvents.Conflict k = conflict;
        nextLog(w, new ArrayList<>(failed), logs, () -> {
            if (k == null) {
                fire(w, events, logs, List.of(), dirty);
            } else {
                host.forge().conflictFiles(w.folder, k.baseBranch(), files -> fire(w, events, logs, files, dirty));
            }
        });
    }

    private void nextLog(Watch w, List<PrWatchAnswer.Check> left, Map<String, String> logs, Runnable then) {
        if (disposed || watches.get(w.chatId) != w) {
            w.acting = false;
            return;
        }
        if (left.isEmpty()) {
            then.run();
            return;
        }
        PrWatchAnswer.Check c = left.remove(0);
        host.forge()
                .failedLog(
                        w.folder,
                        w.forge,
                        List.of(new com.editora.github.ChecksParser.CheckRun(c.name(), c.workflow(), "fail", c.link())),
                        log -> {
                            logs.put(c.name(), log);
                            nextLog(w, left, logs, then);
                        });
    }

    /** Builds the prompt and starts the turn; what it was about counts as handled once it started. */
    private void fire(
            Watch w,
            List<AutofixEvents.Event> events,
            Map<String, String> logs,
            List<String> conflictFiles,
            List<String> dirty) {
        w.acting = false;
        PrWatchAnswer.Pr pr = w.last;
        SessionRecord rec = host.record(w.chatId).orElse(null);
        if (disposed || watches.get(w.chatId) != w || pr == null || rec == null) {
            return;
        }
        List<AutofixEvents.Event> fresh = AutofixEvents.fresh(events, pr); // a push meanwhile made some stale
        if (fresh.isEmpty()) {
            return;
        }
        String prompt = AutofixPrompt.build(
                new AutofixPrompt.Input(
                        w.forge.displayName(),
                        (w.forge == Forge.GITLAB ? "!" : "#") + w.number,
                        pr,
                        fresh,
                        logs,
                        conflictFiles,
                        dirty),
                host::redact);
        guard(w.chatId, true);
        String about = about(w, fresh);
        if (!host.fire(w.chatId, prompt, about)) {
            state(w.chatId, AutofixRecord.State.WAITING, "ade.autofix.waiting.turn");
            return;
        }
        long now = clock.getAsLong();
        AutofixRecord a = rec.autofix() == null ? AutofixRecord.OFF : rec.autofix();
        String conflictBase = "";
        for (AutofixEvents.Event e : fresh) {
            if (e instanceof AutofixEvents.Conflict k) {
                conflictBase = k.base();
            }
        }
        AutofixGate.History next = AutofixGate.fired(history(w, a), fresh, now, conflictBase);
        AutofixEvents.Handled done = AutofixEvents.handled(handled(a), fresh);
        w.before = pr;
        w.checkAfter = false;
        w.fixAnyway = false;
        w.mergedConflictBase = next.mergedConflictBase();
        w.ready = List.of();
        fires++;
        host.notice(w.chatId, Notice.STARTED, tr("ade.autofix.notify.started", about));
        host.update(
                w.chatId,
                r -> r.autofix() == null
                        ? r
                        : r.withAutofix(r.autofix()
                                .withHandled(
                                        done.checksHead(),
                                        done.checkNames(),
                                        done.conflictHead(),
                                        done.conflictBase(),
                                        done.commentId(),
                                        done.commentAt())
                                .withTurns(next.turns(), next.sameFailureName(), next.sameFailureCount())
                                .withState(AutofixRecord.State.WATCHING, "", List.of())));
        changed();
    }

    /**
     * An Auto-fix turn of chat {@code id} ended as {@code ended}: the pull request is read at once and checked
     * against what it was before the turn; a turn that failed counts toward the stop after two.
     */
    void autofixTurnEnded(String id, SessionRecord.Status ended) {
        Watch w = watches.get(id);
        if (w == null) {
            return;
        }
        w.failedTurns = ended == SessionRecord.Status.FAILED ? w.failedTurns + 1 : 0;
        w.checkAfter = w.before != null;
        turnEnded(id);
    }

    /**
     * The check after an Auto-fix turn (D5, D14): true when the turn merged or closed the pull request or armed
     * auto-merge, which stops Auto-fix now. A head that moved is checked with git; a rewritten history stops it once
     * git answers.
     */
    private boolean checkAfterTurn(Watch w, PrWatchAnswer.Pr pr) {
        w.checkAfter = false;
        PrWatchAnswer.Pr before = w.before;
        if (before == null) {
            return false;
        }
        String now = AutofixCheck.breach(before, pr, null);
        if (now != null) {
            stop(w.chatId, now);
            return true;
        }
        if (AutofixCheck.headMoved(before, pr)) {
            w.acting = true;
            host.forge().isAncestor(w.folder, pr.headBranch(), before.head(), pr.head(), ancestor -> {
                w.acting = false;
                if (disposed || watches.get(w.chatId) != w) {
                    return;
                }
                String breach = AutofixCheck.breach(before, pr, ancestor);
                if (breach != null) {
                    stop(w.chatId, breach);
                } else {
                    result(w, before, pr, ancestor != null);
                    consider(w);
                }
            });
        } else {
            result(w, before, pr, false);
        }
        w.before = pr;
        return false;
    }

    /**
     * Says how an Auto-fix turn ended: the head it pushed ({@code fastForward} when git said it descends from the one
     * before), or no push; with the turns this hour against the cap.
     */
    private void result(Watch w, PrWatchAnswer.Pr before, PrWatchAnswer.Pr pr, boolean fastForward) {
        long now = clock.getAsLong();
        int turns = host.record(w.chatId)
                .map(SessionRecord::autofix)
                .map(a -> AutofixGate.recent(a.turns(), now).size())
                .orElse(0);
        String hour = tr("ade.autofix.result.hour", turns, host.caps().perHour());
        if (AutofixCheck.headMoved(before, pr)) {
            String pushed = fastForward
                    ? tr("ade.autofix.result.fastForward", shortHead(pr.head()), shortHead(before.head()))
                    : tr("ade.autofix.result.pushed", shortHead(pr.head()));
            host.notice(w.chatId, Notice.PUSHED, tr("ade.autofix.result", pushed, hour));
        } else {
            host.notice(w.chatId, Notice.NO_CHANGE, tr("ade.autofix.result", tr("ade.autofix.result.noPush"), hour));
        }
    }

    private static String shortHead(String head) {
        return head.length() > 7 ? head.substring(0, 7) : head;
    }

    /** What a turn is about, for its card's head: the pull request, then each event as the status line names it. */
    private static String about(Watch w, List<AutofixEvents.Event> events) {
        List<String> parts = new ArrayList<>();
        parts.add(tr("ade.autofix.card.pr", (w.forge == Forge.GITLAB ? "!" : "#") + w.number));
        for (AutofixEvents.Event e : events) {
            parts.add(AdeAutofixSwitch.eventText(e));
        }
        return String.join(" · ", parts);
    }

    /** Turns chat {@code id}'s switch off by itself for {@code reason}, and tells the user. */
    private void stop(String id, String reason, String... args) {
        turnOff(id, reason, args);
        host.notice(id, Notice.STOPPED, tr(reason, (Object[]) args));
    }

    /** Keeps chat {@code id}'s state with its reason, when it changed. */
    private void state(String id, AutofixRecord.State s, String reason, String... args) {
        List<String> list = List.of(args);
        AutofixRecord now = host.record(id).map(SessionRecord::autofix).orElse(null);
        if (now != null
                && now.on()
                && now.state() == s
                && now.reason().equals(reason)
                && now.reasonArgs().equals(list)) {
            return;
        }
        host.update(
                id,
                rec -> rec.autofix() == null || !rec.autofix().on()
                        ? rec
                        : rec.withAutofix(rec.autofix().withState(s, reason, list)));
        changed();
        if (s == AutofixRecord.State.HELD || s == AutofixRecord.State.PAUSED) {
            host.notice(id, s == AutofixRecord.State.HELD ? Notice.HELD : Notice.PAUSED, tr(reason, (Object[]) args));
        }
    }

    /**
     * Chat {@code id}'s agent guard on or off (D5): the Claude Code CLI's deny rules, the Editora Agent's refusals. It
     * is kept by the agent session id, which a chat that never ran does not have yet; {@link #fire} sets it again.
     */
    private void guard(String id, boolean on) {
        String acp = host.record(id).map(SessionRecord::acpSessionId).orElse(null);
        if (acp != null) {
            com.editora.agent.AgentGuards.guard(acp, on);
        }
    }

    /** Auto-fix turns started since the window opened (tests). */
    int fires() {
        return fires;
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
