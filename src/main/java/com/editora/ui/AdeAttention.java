package com.editora.ui;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.config.Settings;
import com.editora.session.SessionRecord;
import com.editora.terminal.DesktopNotifier;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What in an ADE window gets you to the chat that needs you: the next session waiting on you, auto-advance once a
 * permission is answered, {@code ade.goToSession1} … {@code 9}, the desktop notifications, and how many sessions wait
 * (the header's pill and the title bar; ADE UI/UX review 2026-12-11, W5) (docs/ade-sessions.md). A click on a
 * notification brings the window forward on its session, where the platform reports the click. It reads the window's
 * chats and sides and selects in its list; it changes no chat. FX thread.
 */
final class AdeAttention {

    /**
     * Posts a desktop notification; {@code clicked} runs (on any thread) when the user clicks it, {@code action} naming
     * the click where the desktop shows it.
     */
    @FunctionalInterface
    interface Poster {
        void post(String title, String body, String action, Runnable clicked);
    }

    /**
     * What posts the ADE's notifications: {@link DesktopNotifier}, which reports a click where the platform can. A test
     * swaps it for a list.
     */
    static Poster poster = DesktopNotifier::post;

    private final AdeSessionList list;
    private final Map<String, AdeChat> chats;
    private final AdeSides sides;
    private final Supplier<Settings> settings;
    private final Supplier<AdeWindow.Echo> echo;
    private final Function<String, Optional<SessionRecord>> record;
    private final BooleanSupplier disposed;
    private final Supplier<@Nullable Window> window;
    /** Saves the settings and applies them everywhere: after auto-advance is turned off from its message. */
    private final Runnable settingsChanged;
    /**
     * Whether chat {@code id} works on an open objective, which tells of its turn's end itself (a decision asked, or
     * ready for review): then a finished turn posts nothing of its own (O7). None, until the window says.
     */
    java.util.function.Predicate<String> objectiveTells = id -> false;

    /** How many sessions wait on you, as last listed. */
    private final ReadOnlyIntegerWrapper waiting = new ReadOnlyIntegerWrapper();

    /**
     * Whether the ADE window is shown and has the focus: a notification for a chat shown waits on it, and so does a
     * pull-request poll (AdePrWatch). A test seam: a test's replacement reaches both.
     */
    BooleanSupplier windowFocused;

    AdeAttention(
            AdeSessionList list,
            Map<String, AdeChat> chats,
            AdeSides sides,
            Supplier<Settings> settings,
            Supplier<AdeWindow.Echo> echo,
            Function<String, Optional<SessionRecord>> record,
            Supplier<@Nullable Window> window,
            BooleanSupplier disposed,
            Runnable settingsChanged) {
        this.list = list;
        this.window = window;
        this.settingsChanged = settingsChanged;
        this.chats = chats;
        this.sides = sides;
        this.settings = settings;
        this.echo = echo;
        this.record = record;
        this.disposed = disposed;
        this.windowFocused = () -> {
            Window w = window.get();
            return w != null && w.isShowing() && w.isFocused();
        };
    }

    /**
     * Shows the next session waiting on you (a permission or a question), after the one selected in the list's order
     * and round to the start; says so when none waits.
     */
    void nextWaiting() {
        SessionRecord selected = list.selected();
        SessionRecord next = nextWaiting(list.shownChats(), selected == null ? null : selected.id(), this::waits);
        if (next == null) {
            echo.get().say(tr("ade.session.noneWaiting"));
            return;
        }
        bringForward(next);
    }

    /** How many sessions wait on you (W5): what {@link #listed} counted last. */
    ReadOnlyIntegerProperty waiting() {
        return waiting.getReadOnlyProperty();
    }

    /** The window's chats were listed again ({@code records}, archived ones included): the waiting count follows. */
    void listed(List<SessionRecord> records) {
        waiting.set(waitingCount(records, this::waits));
        AdeTray.get().listed(trayRows(records, this::waits)); // the tray icon's count and menu (docs/ade-tray.md)
    }

    /** Pure: {@code records} not archived, as the tray icon sees them: title, waiting on you ({@code waits}), working. */
    static List<AdeTray.Row> trayRows(List<SessionRecord> records, Predicate<SessionRecord> waits) {
        List<AdeTray.Row> rows = new java.util.ArrayList<>();
        for (SessionRecord r : records) {
            if (!r.archived()) {
                rows.add(new AdeTray.Row(
                        r.id(), AdeSessionList.titleOf(r), waits.test(r), r.status() == SessionRecord.Status.WORKING));
            }
        }
        return rows;
    }

    /** Pure: how many of {@code records} are not archived and {@code waits} — Go to Next Waiting's sessions. */
    static int waitingCount(List<SessionRecord> records, Predicate<SessionRecord> waits) {
        int n = 0;
        for (SessionRecord r : records) {
            if (!r.archived() && waits.test(r)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Whether {@code r} waits on you: its turn looks stuck (H7), or it is listed so and, for a chat whose transcript
     * this window holds, with a request still unanswered there (the catalog hears an answer a moment after the
     * transcript does).
     */
    private boolean waits(SessionRecord r) {
        if (list.looksStuck(r.id())) {
            return true;
        }
        if (r.status() != SessionRecord.Status.NEEDS_YOU) {
            return false;
        }
        AdeChat chat = chats.get(r.id());
        return chat == null || chat.transcript().pendingPermissions() > 0;
    }

    /**
     * Pure: the first chat in {@code shown} (the list's order) after {@code fromId}, round to the start, that
     * {@code waits}; never {@code fromId} itself. Null when none does.
     */
    static @Nullable SessionRecord nextWaiting(
            List<SessionRecord> shown, @Nullable String fromId, Predicate<SessionRecord> waits) {
        int from = -1;
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).id().equals(fromId)) {
                from = i;
                break;
            }
        }
        for (int n = 1; n <= shown.size(); n++) {
            SessionRecord r = shown.get(Math.floorMod(from + n, shown.size()));
            if (!r.id().equals(fromId) && waits.test(r)) {
                return r;
            }
        }
        return null;
    }

    /**
     * The shown chat's permission was answered: when it asks nothing more and auto-advance is on (the setting), the
     * next session waiting on you comes forward. The chat answered is still listed as waiting until the catalog
     * hears it, so it is skipped by id.
     */
    void answered(AdeChat chat) {
        if (disposed.getAsBoolean()
                || !chat.id.equals(sides.focused.shownId)
                || chat.transcript().pendingPermissions() > 0
                || !settings.get().isAdeAutoAdvance()) {
            return;
        }
        chat.waiting = false;
        SessionRecord next = nextWaiting(list.shownChats(), chat.id, this::waits);
        if (next != null) {
            bringForward(next);
            // How to stay instead, where it is said (W4): the link turns auto-advance off.
            echo.get()
                    .sayWithAction(
                            tr("ade.session.advanced", AdeSessionList.titleOf(next)),
                            tr("ade.session.advanced.turnOff"),
                            this::turnOffAutoAdvance);
        }
    }

    /** The auto-advance message's link: the setting off, saved and applied, and the status line says how back. */
    void turnOffAutoAdvance() {
        settings.get().setAdeAutoAdvance(false);
        settingsChanged.run();
        echo.get().say(tr("ade.session.autoAdvanceOff"));
    }

    /**
     * Selects {@code record} in the list, which shows it, and puts the keyboard in its composer (or the list, for a
     * chat not running). A waiting request never takes the focus: it docks on the composer, where Enter answers it,
     * and its chords answer it from anywhere.
     */
    private void bringForward(SessionRecord record) {
        if (list.select(record.id())) {
            focusChat();
        }
    }

    /** Puts the keyboard in the focused side's composer, or the list when that side shows no running chat. */
    void focusChat() {
        if (sides.focused.center.getBottom() == sides.focused.composer) {
            sides.focused.composer.focusInput();
        } else {
            list.focusList();
        }
    }

    /** Selects the {@code n}th session in the list as it is shown (1 is the first), and puts the keyboard on it. */
    void goToSession(int n) {
        List<SessionRecord> shown = list.shownChats();
        if (n < 1 || n > shown.size()) {
            echo.get().say(tr("ade.session.noNth", n));
            return;
        }
        bringForward(shown.get(n - 1));
    }

    /**
     * A desktop notification that {@code chat} waits on you, ended its turn, failed or looks stuck, as Settings say for
     * that kind: off, unless you look at it (the ADE window has the focus and shows it, on either side of the split),
     * or always. Looks stuck follows the Needs you setting. A finished turn, when you are not looking, is worth one
     * only when its reply asks you something (H12); "always" still posts every one. Only for chats the ADE runs: an
     * IDE window notifies about its own.
     */
    void notice(AdeChat chat, AgentAttention.Notice notice) {
        if (chat.session == null || disposed.getAsBoolean()) {
            return;
        }
        Settings settings = this.settings.get();
        String mode = switch (notice) {
            case NEEDS_YOU, LOOKS_STUCK -> settings.getAdeNotifyNeedsYou();
            case DONE -> settings.getAdeNotifyDone();
            case FAILED -> settings.getAdeNotifyFailed();
        };
        boolean viewing = sides.showing(chat.id) && windowFocused.getAsBoolean(); // either side of the split
        AgentAttention.Mode m = AgentAttention.Mode.of(mode);
        if (!AgentAttention.posts(m, viewing)) {
            return;
        }
        boolean asks = notice == AgentAttention.Notice.DONE
                && AgentAttention.asksSomething(chat.transcript().lastReply());
        if (notice == AgentAttention.Notice.DONE && m != AgentAttention.Mode.ALWAYS && !asks) {
            return; // a turn that ended without a question waits in the list, not on the desktop
        }
        if (notice == AgentAttention.Notice.DONE && objectiveTells.test(chat.id)) {
            return; // its objective tells what the end of the turn means: a decision, or ready for review (O7)
        }
        // The record may not have heard the chat's first title yet (catalog writes land a moment later).
        String title = record.apply(chat.id)
                .map(SessionRecord::title)
                .filter(t -> !t.isBlank())
                .orElse(chat.transcript().title());
        if (title.isBlank()) {
            title = tr("ade.session.untitled");
        }
        String body = switch (notice) {
            case NEEDS_YOU -> tr("agent.notify.needsYou");
            case DONE -> tr(asks ? "ade.notify.question" : "agent.notify.done");
            case FAILED -> tr("ade.notify.failed");
            case LOOKS_STUCK -> tr("ade.notify.stuck");
        };
        String id = chat.id;
        poster.post(
                tr("ade.notify.title", title),
                body,
                tr("ade.notify.open"),
                () -> Platform.runLater(() -> openFromNotification(id)));
    }

    /**
     * A click on the notification for chat {@code id}: the window comes forward on that session, its composer focused,
     * as Go to Next Waiting brings one (W5). Nothing once the window has gone or the chat is no longer listed.
     */
    void openFromNotification(String id) {
        if (disposed.getAsBoolean()) {
            return;
        }
        record.apply(id).ifPresent(this::bringForward);
        toFront();
    }

    /** Brings the window forward: out of the tray when it is hidden there, out of the dock when it was minimised. */
    void toFront() {
        if (window.get() instanceof Stage stage) {
            if (!stage.isShowing()) {
                stage.show(); // hidden in the tray (docs/ade-tray.md)
            }
            if (stage.isIconified()) {
                stage.setIconified(false);
            }
            stage.toFront();
            stage.requestFocus();
        }
    }

    /** Whether you look at chat {@code id}: the ADE window has the focus and shows it, on either side of the split. */
    boolean viewing(String id) {
        return sides.showing(id) && windowFocused.getAsBoolean();
    }

    /**
     * A desktop notification of what Auto-fix did for chat {@code id} (docs/ade-autofix.md, "Notifications"), as
     * Settings' {@code adeNotifyAutofix} says, or {@code adeNotifyAutofixStarted} for a turn it {@code started}. The
     * chat need not run here: Auto-fix watches chats that are not open.
     */
    void autofix(String id, boolean started, String body) {
        if (disposed.getAsBoolean()) {
            return;
        }
        Settings settings = this.settings.get();
        String mode = started ? settings.getAdeNotifyAutofixStarted() : settings.getAdeNotifyAutofix();
        if (!AgentAttention.posts(AgentAttention.Mode.of(mode), viewing(id))) {
            return;
        }
        String title = record.apply(id)
                .map(SessionRecord::title)
                .filter(t -> !t.isBlank())
                .orElse(tr("ade.session.untitled"));
        poster.post(
                tr("ade.notify.title", title),
                body,
                tr("ade.notify.open"),
                () -> Platform.runLater(() -> openFromNotification(id))); // a click opens the chat, as for a turn's
    }
}
