package com.editora.ui;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.config.Settings;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What in an ADE window gets you to the chat that needs you: the next session waiting on you, auto-advance once a
 * permission is answered, {@code ade.goToSession1} … {@code 9}, and the desktop notifications (docs/ade-sessions.md).
 * It reads the window's chats and sides and selects in its list; it changes no chat. FX thread.
 */
final class AdeAttention {
    private final AdeSessionList list;
    private final Map<String, AdeChat> chats;
    private final AdeSides sides;
    private final Supplier<Settings> settings;
    private final Supplier<AdeWindow.Echo> echo;
    private final Function<String, Optional<SessionRecord>> record;
    private final BooleanSupplier disposed;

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
            BooleanSupplier disposed) {
        this.list = list;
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

    /**
     * Whether {@code r} waits on you: listed so, and, for a chat whose transcript this window holds, with a request
     * still unanswered there (the catalog hears an answer a moment after the transcript does).
     */
    private boolean waits(SessionRecord r) {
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
            echo.get().say(tr("ade.session.advanced", AdeSessionList.titleOf(next)));
        }
    }

    /**
     * Selects {@code record} in the list, which shows it, and puts the keyboard in its composer (or the list, for a
     * chat not running). A permission card never takes the focus; its chords answer it from there.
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
     * A desktop notification that {@code chat} waits on you, ended its turn or failed, as Settings say for that kind:
     * off, unless you look at it (the ADE window has the focus and shows it, on either side of the split), or
     * always. Only for chats the ADE runs: an IDE window notifies about its own.
     */
    void notice(AdeChat chat, AgentAttention.Notice notice) {
        if (chat.session == null || disposed.getAsBoolean()) {
            return;
        }
        Settings settings = this.settings.get();
        String mode = switch (notice) {
            case NEEDS_YOU -> settings.getAdeNotifyNeedsYou();
            case DONE -> settings.getAdeNotifyDone();
            case FAILED -> settings.getAdeNotifyFailed();
        };
        boolean viewing = sides.showing(chat.id) && windowFocused.getAsBoolean(); // either side of the split
        if (!AgentAttention.posts(AgentAttention.Mode.of(mode), viewing)) {
            return;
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
            case DONE -> tr("agent.notify.done");
            case FAILED -> tr("ade.notify.failed");
        };
        AgentOpsHost.poster.accept(tr("ade.notify.title", title), body);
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
        AgentOpsHost.poster.accept(tr("ade.notify.title", title), body);
    }
}
