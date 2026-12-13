package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import com.editora.autofix.AutofixEvents;
import com.editora.autofix.AutofixGate;
import com.editora.config.Settings;
import com.editora.github.Forge;
import com.editora.github.PrViewParser;
import com.editora.github.PrWatchAnswer;
import com.editora.session.AutofixRecord;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's Auto-fix switches (docs/ade-autofix.md, "The UI"): whether a chat's switch may be turned on and
 * why not, turning it on and off, the PR pane's status line, and the catalog's changes. It makes {@link AdeAutofix}
 * only the first time a switch is turned on, or when a listing holds a record whose switch is on (a relaunch, D10):
 * with no switch on, no Auto-fix class beyond this one loads, nothing is timed and nothing is asked. FX thread.
 */
final class AdeAutofixSwitch {

    /** What the switches ask of the window. */
    interface Host {
        Optional<SessionRecord> record(String id);

        /** Every chat's record, as last listed. */
        List<SessionRecord> records();

        void update(String id, UnaryOperator<SessionRecord> change);

        /** {@link AdeAutofix.Host#chatNow}. */
        AdeAutofix.@Nullable ChatNow chatNow(String id);

        /** {@link AdeAutofix.Host#fire}. */
        boolean fire(String id, String prompt, String about);

        /** {@link AdeAutofix.Host#notice}. */
        void notice(String id, AdeAutofix.Notice kind, String text);

        /** {@link AdeAutofix.Host#redact}. */
        String redact(String text);

        /** The app's settings, for Auto-fix's rules and caps; null keeps the defaults (tests). */
        default @Nullable Settings settings() {
            return null;
        }
    }

    /** What wakes a chat, from the settings (D1, D2, D12); the defaults with none. */
    static AutofixEvents.Rules rulesOf(@Nullable Settings s) {
        if (s == null) {
            return AutofixEvents.Rules.DEFAULT;
        }
        AutofixEvents.CommentPolicy comments = switch (s.getAdeAutofixComments()) {
            case Settings.ADE_AUTOFIX_COMMENTS_OFF -> AutofixEvents.CommentPolicy.OFF;
            case Settings.ADE_AUTOFIX_COMMENTS_APPS -> AutofixEvents.CommentPolicy.WRITE_ACCESS_AND_APPS;
            default -> AutofixEvents.CommentPolicy.WRITE_ACCESS;
        };
        return new AutofixEvents.Rules(
                s.isAdeAutofixConflicts(), comments, Settings.globsOf(s.getAdeAutofixIgnoredChecks()));
    }

    /** The caps, from the settings (D6); the defaults with none. */
    static AutofixGate.Caps capsOf(@Nullable Settings s) {
        return s == null
                ? AutofixGate.Caps.DEFAULT
                : new AutofixGate.Caps(s.getAdeAutofixPerHour(), s.getAdeAutofixStopAfter());
    }

    private final AdePrHost forge;
    private final Host host;
    private final LongSupplier clock;
    private final Supplier<AdePrWatch> prWatch;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private @Nullable AdeAutofix engine;

    AdeAutofixSwitch(AdePrHost forge, Host host, LongSupplier clock, Supplier<AdePrWatch> prWatch) {
        this.forge = forge;
        this.host = host;
        this.clock = clock;
        this.prWatch = prWatch;
    }

    /** Auto-fix itself, or null while no switch was on in this window. */
    @Nullable
    AdeAutofix engine() {
        return engine;
    }

    /** Tells {@code listener} whenever a switch or a watch changed; the returned runnable stops it. */
    Runnable listen(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** Whether chat {@code id}'s switch is on in this window. */
    boolean on(String id) {
        AdeAutofix e = engine;
        return e != null && e.watching(id);
    }

    /** Whether mode {@code id} never asks (D4): a bypass mode, which Auto-fix does not run in. Claude's Auto asks. */
    static boolean bypass(@Nullable String id) {
        return AdeAgentChoices.risky(id) && !"auto".equalsIgnoreCase(id == null ? "" : id.strip());
    }

    /** Whether mode {@code id} is Plan, which cannot push. */
    static boolean plan(@Nullable String id) {
        return id != null && id.strip().toLowerCase(Locale.ROOT).equals("plan");
    }

    /**
     * Why the shown chat's switch cannot be turned on now, or {@code ""} when it can. A switch that is on can always
     * be turned off.
     */
    String whyNot(AdePrWatch.Snapshot s) {
        SessionRecord r = s.record();
        if (r == null) {
            return tr("ade.folderPane.noSession");
        }
        if (on(r.id())) {
            return "";
        }
        AdePr.Where w = s.where();
        if (w != null && !w.ready()) {
            return AdePr.problemText(w);
        }
        PrViewParser.PrDetail pr = s.status().pr();
        if (pr == null || !AdePr.open(pr) || s.folder() == null || s.forge() == null) {
            return s.reading() ? tr("ade.pr.reading") : tr("ade.autofix.why.noPr");
        }
        if (bypass(r.mode())) {
            return tr("ade.autofix.why.bypass");
        }
        if (plan(r.mode())) {
            return tr("ade.autofix.why.plan");
        }
        SessionRecord other = watcherOf(r, s.forge(), pr.number());
        if (other != null) {
            return tr("ade.autofix.why.samePr", AdeSessionList.titleOf(other));
        }
        return "";
    }

    /** Another chat whose switch is on for the same pull request (one per pull request), or null. */
    private @Nullable SessionRecord watcherOf(SessionRecord r, @Nullable Forge f, int number) {
        for (SessionRecord o : host.records()) {
            if (!o.id().equals(r.id())
                    && on(o.id())
                    && o.prNumber() == number
                    && f != null
                    && f.id().equals(o.forge())
                    && sameRepository(r, o)) {
                return o;
            }
        }
        return null;
    }

    /** Whether two chats work in the same repository: the same project folder. */
    private static boolean sameRepository(SessionRecord a, SessionRecord b) {
        return a.projectFolder().equals(b.projectFolder());
    }

    /**
     * The shown chat's switch, flipped: on for its open pull request ({@link #whyNot} says when it may not be), or off.
     * Returns what to say when it could not be turned on, else {@code ""}.
     */
    String toggle(AdePrWatch.Snapshot s) {
        SessionRecord r = s.record();
        if (r == null) {
            return tr("ade.folderPane.noSession");
        }
        AdeAutofix e = engine;
        if (e != null && e.watching(r.id())) {
            e.turnOff(r.id(), "");
            return "";
        }
        String why = whyNot(s);
        if (!why.isEmpty()) {
            return why;
        }
        PrViewParser.PrDetail pr = java.util.Objects.requireNonNull(s.status().pr());
        made().turnOn(
                        r,
                        java.util.Objects.requireNonNull(s.folder()),
                        java.util.Objects.requireNonNull(s.forge()),
                        blankToNull(pr.url()),
                        pr.number());
        return "";
    }

    /**
     * Turns chat {@code r}'s switch on for pull request {@code number} on {@code forge} with no question asked (tests;
     * the PR pane goes through {@link #toggle}, which says when it may not).
     */
    void turnOn(SessionRecord r, Path folder, Forge forge, @Nullable String url, int number) {
        made().turnOn(r, folder, forge, url, number);
    }

    /** The engine, made now if it was not yet. */
    private AdeAutofix made() {
        AdeAutofix e = engine;
        if (e == null) {
            e = new AdeAutofix(
                    new AdeAutofix.Host() {
                        @Override
                        public AdePrHost forge() {
                            return forge;
                        }

                        @Override
                        public Optional<SessionRecord> record(String id) {
                            return host.record(id);
                        }

                        @Override
                        public void update(String id, UnaryOperator<SessionRecord> change) {
                            host.update(id, change);
                        }

                        @Override
                        public AutofixEvents.Rules rules() {
                            return rulesOf(host.settings());
                        }

                        @Override
                        public AutofixGate.Caps caps() {
                            return capsOf(host.settings());
                        }

                        @Override
                        public AdeAutofix.@Nullable ChatNow chatNow(String id) {
                            return host.chatNow(id);
                        }

                        @Override
                        public boolean fire(String id, String prompt, String about) {
                            return host.fire(id, prompt, about);
                        }

                        @Override
                        public void notice(String id, AdeAutofix.Notice kind, String text) {
                            host.notice(id, kind, text);
                        }

                        @Override
                        public String redact(String text) {
                            return host.redact(text);
                        }
                    },
                    clock);
            engine = e;
            AdePrWatch watch = prWatch.get();
            AdeAutofix made = e;
            e.read(watch::fed);
            e.listen(() -> {
                watch.feedChanged();
                changed();
            });
            watch.feed(new AdePrWatch.Feed() {
                @Override
                public boolean watches(String id) {
                    return made.watching(id);
                }

                @Override
                public PrWatchAnswer.@Nullable Pr last(String id) {
                    return made.last(id);
                }

                @Override
                public void pollNow(String id) {
                    made.pollNow(id);
                }
            });
        }
        return e;
    }

    /**
     * The catalog listed {@code all}: a record whose switch is on is watched again (the window opened, D10), and the
     * watched chats that were archived, deleted or switched to a bypass mode stop. With no switch on anywhere and none
     * turned on here, nothing is made.
     */
    void listed(List<SessionRecord> all) {
        AdeAutofix e = engine;
        if (e == null) {
            boolean any = false;
            for (SessionRecord r : all) {
                any |= r.autofixOn() && !r.archived();
            }
            if (!any) {
                return;
            }
            e = made();
        }
        e.listed(all, AdeAutofixSwitch::target);
    }

    /** Where chat {@code r}'s pull request is, from its record: null when it names none. */
    static AdeAutofix.@Nullable Target target(SessionRecord r) {
        Path folder = AdeChat.folderOf(r);
        Forge f = forgeOf(r.forge());
        if (folder == null || f == null || r.prNumber() <= 0) {
            return null;
        }
        return new AdeAutofix.Target(folder, f, null, r.prNumber());
    }

    /** The forge whose id is {@code id}, or null. */
    static @Nullable Forge forgeOf(@Nullable String id) {
        for (Forge f : Forge.values()) {
            if (f.id().equals(id)) {
                return f;
            }
        }
        return null;
    }

    /** A turn of chat {@code id} ended: its pull request is read at once. */
    void turnEnded(String id) {
        AdeAutofix e = engine;
        if (e != null) {
            e.turnEnded(id);
        }
    }

    /** An Auto-fix turn of chat {@code id} ended as {@code ended}: the check after it runs on the next read. */
    void autofixTurnEnded(String id, SessionRecord.Status ended) {
        AdeAutofix e = engine;
        if (e != null) {
            e.autofixTurnEnded(id, ended);
        }
    }

    /** Fix anyway for chat {@code id}'s dirty worktree. */
    void fixAnyway(String id) {
        AdeAutofix e = engine;
        if (e != null) {
            e.fixAnyway(id);
        }
    }

    /** Whether chat {@code id}'s Auto-fix ignores check {@code name} (D12). */
    boolean ignores(String id, String name) {
        return host.record(id)
                .map(SessionRecord::autofix)
                .map(a -> a.ignoredChecks().contains(name))
                .orElse(false);
    }

    /**
     * Check {@code name} ignored by chat {@code id}'s Auto-fix, or watched again (D12): kept with the chat, whether
     * its switch is on or not.
     */
    void ignoreCheck(String id, String name, boolean ignore) {
        host.update(id, r -> {
            AutofixRecord a = r.autofix() == null ? AutofixRecord.OFF : r.autofix();
            List<String> names = new ArrayList<>(a.ignoredChecks());
            names.remove(name);
            if (ignore) {
                names.add(name);
            }
            return r.withAutofix(a.withIgnoredChecks(names));
        });
        changed();
    }

    /** Every switch off ("stop everything"). */
    void turnOffAll() {
        AdeAutofix e = engine;
        if (e != null) {
            e.turnOffAll();
        }
    }

    /** The window closes. */
    void dispose() {
        AdeAutofix e = engine;
        if (e != null) {
            e.dispose();
        }
        listeners.clear();
    }

    /**
     * The PR pane's status line for chat {@code r} ({@code ""}: none): what the watch found, why it waits, or why it
     * stopped.
     */
    String statusLine(SessionRecord r) {
        return statusLine(engine, r, clock.getAsLong());
    }

    /** {@link #statusLine(SessionRecord)} as {@code e} has it at {@code now}. */
    static String statusLine(@Nullable AdeAutofix e, SessionRecord r, long now) {
        AdeAutofix.View v = e == null ? null : e.view(r.id());
        if (v == null) {
            Stopped stopped = stoppedOf(r);
            return stopped == null ? "" : stopped.line();
        }
        String forgeName = v.forge() == null ? "" : v.forge().displayName();
        if (v.hostWait().waiting(now)) {
            return v.hostWait().reason() == com.editora.autofix.AutofixPoll.WaitReason.RATE_LIMIT
                    ? tr(
                            "ade.autofix.status.rateLimit",
                            forgeName,
                            time(v.hostWait().until()))
                    : tr(
                            "ade.autofix.status.backoff",
                            forgeName,
                            time(v.hostWait().until()));
        }
        if (!v.error().isEmpty()) {
            return tr("ade.autofix.status.failed", v.error().lines().findFirst().orElse(""));
        }
        if (v.checkedAt() == 0) {
            return tr("ade.autofix.status.starting");
        }
        AutofixRecord a = r.autofix();
        if (a != null
                && a.on()
                && a.state() != AutofixRecord.State.WATCHING
                && a.state() != AutofixRecord.State.STOPPED
                && !a.reason().isEmpty()) {
            return tr(a.reason(), a.reasonArgs().toArray()); // waiting, held or paused, and why
        }
        String line = tr("ade.autofix.status.watching", time(v.checkedAt()));
        List<String> found = new ArrayList<>();
        for (com.editora.autofix.AutofixEvents.Event ev : v.ready()) {
            found.add(eventText(ev));
        }
        if (!found.isEmpty()) {
            return tr("ade.autofix.status.found", line, String.join(", ", found));
        }
        if (v.settlesAt() > 0) {
            return tr("ade.autofix.status.settling", line, time(v.settlesAt()));
        }
        return line;
    }

    /** An event, as the status line names it. */
    static String eventText(com.editora.autofix.AutofixEvents.Event ev) {
        return switch (ev) {
            case com.editora.autofix.AutofixEvents.ChecksFailed c ->
                tr(
                        "ade.autofix.event.checks",
                        String.join(
                                ", ",
                                c.failed().stream()
                                        .map(PrWatchAnswer.Check::name)
                                        .toList()));
            case com.editora.autofix.AutofixEvents.Conflict c -> tr("ade.autofix.event.conflict", c.baseBranch());
            case com.editora.autofix.AutofixEvents.Comments c ->
                tr("ade.autofix.event.comments", c.comments().size());
        };
    }

    /** Why a chat's switch stopped by itself, kept in its record until it is turned on again. */
    private record Stopped(String reason, List<String> args) {
        String line() {
            return tr("ade.autofix.status.stopped", tr(reason, args.toArray()));
        }
    }

    private static @Nullable Stopped stoppedOf(SessionRecord r) {
        AutofixRecord a = r.autofix();
        if (a == null
                || a.on()
                || a.state() != AutofixRecord.State.STOPPED
                || a.reason().isEmpty()) {
            return null;
        }
        return new Stopped(a.reason(), a.reasonArgs());
    }

    static String time(long epochMillis) {
        return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(Locale.getDefault())
                .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private void changed() {
        for (Runnable l : listeners) {
            l.run();
        }
    }
}
