package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.stage.Stage;

import com.editora.config.Settings;
import com.editora.tray.Tray;
import com.editora.tray.TrayView;
import com.editora.tray.Trays;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's tray icon (docs/ade-tray.md): while the ADE window is open, an icon in the system tray (the menu bar on
 * macOS) shows whether its sessions work or wait on you, its tooltip says how many, and its menu lists the sessions
 * that wait (choosing one brings the window forward on it), Show ADE and Quit Editora. With "Closing the ADE window
 * keeps it in the tray" on, closing the window hides it there and its sessions go on. Notifications stay
 * {@code DesktopNotifier}'s on every OS (Pauta TRAY-09).
 *
 * <p>One per app, as there is one ADE window ({@link AdeWindows}); the window {@link #attach attaches} when it shows and
 * {@link #detach detaches} when it closes or the app quits. FX thread. The tray itself ({@code com.editora.tray}) is
 * made only when the setting is on and the window is open, so a launch without the ADE loads none of it.
 */
final class AdeTray {

    private static final Logger LOG = Logger.getLogger(AdeTray.class.getName());

    /** The menu's ids: Show ADE, Quit Editora, the status line; the waiting sessions from {@link #SESSION_BASE}. */
    static final int SHOW = 1;

    static final int QUIT = 2;
    static final int STATUS = 3;
    static final int MORE = 4;
    static final int SESSION_BASE = 100;

    /** The most waiting sessions the menu lists; the rest are counted on one line. */
    static final int MAX_SESSIONS = 9;

    /** The longest session title in the menu, in characters, before it is cut. */
    static final int MAX_TITLE = 60;

    /** One session as the tray sees it: its id, its title, and whether it waits on you or works. */
    record Row(String id, String title, boolean waits, boolean working) {}

    /** The tray's view and, by menu position from {@link #SESSION_BASE}, the session each item opens. */
    record Menu(TrayView view, List<String> sessions) {}

    /** What the tray asks of the ADE window. */
    interface Owner {
        /** The ADE window. */
        Stage stage();

        /** Brings the window forward on session {@code id}, its composer focused. */
        void open(String id);

        /** Quits the app, as the ADE's Quit does (its one question, then each IDE window's unsaved files). */
        void quit();

        /** Says {@code text} in the window's status line. */
        void say(String text);
    }

    /** Makes the platform's tray: {@link Trays#create}. A test swaps it for a fake. */
    static Function<Tray.Events, @Nullable Tray> factory = Trays::create;

    private static @Nullable AdeTray app;

    private @Nullable Owner owner;
    private @Nullable Tray tray;
    /** Whether the desktop shows the icon now: only then does a close hide the window. */
    private boolean available;
    /** Whether the window is hidden in the tray (closed with "keeps it in the tray" on). */
    private boolean hidden;
    /** JavaFX's implicit exit as it was before the window hid, given back when it shows again. */
    private boolean implicitExitBefore = true;
    /** The reason last logged for no tray, so a desktop without one is said once, not on every relisting. */
    private String unavailableSaid = "";
    /** Whether "keeps it in the tray" is on, as last applied: with no icon, the window then says closing closes it. */
    private boolean closeToTray;
    /**
     * Whether the window started minimized for {@code --minimized} and waits for the icon's first answer: hidden behind
     * the icon when it comes, shown when none does (Pauta TRAY-05).
     */
    private boolean startBehind;

    private List<Row> rows = List.of();
    private List<String> sessions = List.of();
    private final ChangeListener<Boolean> showing = (o, was, now) -> {
        if (now) {
            shownAgain();
        }
    };

    /** The app's tray. FX thread. */
    static AdeTray get() {
        AdeTray t = app;
        if (t == null) {
            t = new AdeTray();
            app = t;
        }
        return t;
    }

    /**
     * The window about to open was started with {@code --minimized}, and is minimized: once the icon is up it hides
     * behind it; if none comes it is shown, with the reason in its status line; with the icon turned off it stays
     * minimized. Before {@link #attach}.
     */
    void startBehindIcon() {
        startBehind = true;
    }

    /** The ADE window is on screen: the icon shows, as {@code settings} say. */
    void attach(Owner owner, Settings settings) {
        if (this.owner != null) {
            detach();
        }
        this.owner = owner;
        owner.stage().showingProperty().addListener(showing);
        settingsApplied(settings);
    }

    /** The ADE window closed, or the app quits: the icon goes, and the app quits by itself again when it should. */
    void detach() {
        Owner was = owner;
        owner = null;
        startBehind = false;
        if (was != null) {
            was.stage().showingProperty().removeListener(showing);
        }
        stop();
        shownAgain();
    }

    /** Settings were applied: the icon follows "Show an icon in the system tray". */
    void settingsApplied(Settings settings) {
        boolean turnedOn = settings.isAdeCloseToTray() && !closeToTray;
        closeToTray = settings.isAdeCloseToTray();
        if (turnedOn && tray != null && !available && !unavailableSaid.isEmpty()) {
            sayNoIcon(unavailableSaid); // "keeps it in the tray" turned on where no icon came (TRAY-02)
        }
        boolean wanted = settings.isAdeTrayIcon();
        if (!wanted) {
            startBehind = false; // no icon was asked for: the window stays minimized (TRAY-05)
        }
        if (wanted && tray == null && owner != null) {
            start();
        } else if (!wanted && tray != null) {
            stop();
            if (hidden) {
                reveal(); // a window hidden in the tray must not be left with no way back
            }
        }
    }

    /** The ADE window's sessions were listed again: the icon, its tooltip and its menu follow. */
    void listed(List<Row> listed) {
        rows = List.copyOf(listed);
        push();
    }

    /**
     * The ADE window is being closed: with "keeps it in the tray" on and the icon shown, hides it there and returns
     * true, its sessions going on; false, doing nothing, when the window should close. While it is hidden the app
     * does not quit as its last IDE window closes.
     */
    boolean hideToTray(Stage stage, Settings settings) {
        if (!settings.isAdeCloseToTray() || tray == null || !available || owner == null) {
            return false;
        }
        hide(stage);
        return true;
    }

    /** Hides {@code stage} behind the icon; while it is hidden the app does not quit as its last IDE window closes. */
    private void hide(Stage stage) {
        if (!hidden) {
            implicitExitBefore = Platform.isImplicitExit();
        }
        hidden = true;
        Platform.setImplicitExit(false); // no IDE window open: hiding the last window must not end the app
        stage.hide();
    }

    /** Whether the window is hidden in the tray. */
    boolean hidden() {
        return hidden;
    }

    /** Whether the icon is shown. A test seam. */
    boolean available() {
        return available;
    }

    private void start() {
        Tray made = factory.apply(new Tray.Events() {
            @Override
            public void activated() {
                Platform.runLater(AdeTray.this::reveal);
            }

            @Override
            public void chosen(int id) {
                Platform.runLater(() -> choose(id));
            }

            @Override
            public void availability(boolean shown, String reason) {
                Platform.runLater(() -> availabilityChanged(shown, reason));
            }
        });
        tray = made;
        if (made != null) {
            push();
        } else if (startBehind) {
            startBehind = false;
            reveal(); // an icon was asked for and none can be made: the window is what is left (TRAY-05)
        }
    }

    private void stop() {
        Tray was = tray;
        tray = null;
        available = false;
        if (was != null) {
            was.dispose();
        }
    }

    private void push() {
        Tray t = tray;
        if (t == null) {
            return;
        }
        Menu menu = menu(rows);
        sessions = menu.sessions();
        t.show(menu.view());
    }

    private void availabilityChanged(boolean shown, String reason) {
        if (tray == null) {
            return; // a tray stopped since
        }
        available = shown;
        boolean starting = startBehind;
        startBehind = false;
        Owner o = owner;
        if (shown) {
            unavailableSaid = "";
            if (starting && o != null) {
                hide(o.stage()); // --minimized: the window waits behind the icon (TRAY-05)
            }
            return;
        }
        boolean said = false;
        if (!reason.equals(unavailableSaid)) {
            unavailableSaid = reason;
            LOG.log(Level.INFO, "No ADE tray icon: " + reason);
            if (closeToTray) {
                sayNoIcon(reason);
                said = true;
            }
        }
        if (starting) {
            if (!said) {
                sayNoIcon(reason); // the icon that was asked for did not come: the window says why (TRAY-02)
            }
            reveal();
        } else if (hidden) {
            reveal(); // the icon went: a window hidden in it comes back, or it could not be reached
        }
    }

    /**
     * Says in the window's status line that no icon came, why, and that closing the window therefore closes it, so a
     * close that does not hide is not taken for a bug (TRAY-02, Pauta 6.2.0).
     */
    private void sayNoIcon(String reason) {
        Owner o = owner;
        if (o != null) {
            o.say(tr("ade.tray.none", reason));
        }
    }

    /** A menu item was chosen. */
    void choose(int id) {
        Owner o = owner;
        if (o == null) {
            return;
        }
        if (id == SHOW) {
            reveal();
        } else if (id == QUIT) {
            reveal(); // the quit's question is asked over the window
            o.quit();
        } else if (id >= SESSION_BASE && id - SESSION_BASE < sessions.size()) {
            String session = sessions.get(id - SESSION_BASE);
            reveal();
            o.open(session);
        }
    }

    /** Shows the ADE window, from the tray or behind others, and puts it in front. */
    void reveal() {
        Owner o = owner;
        if (o == null) {
            return;
        }
        Stage stage = o.stage();
        if (!stage.isShowing()) {
            stage.show();
        }
        if (stage.isIconified()) {
            stage.setIconified(false);
        }
        stage.toFront();
        stage.requestFocus();
    }

    /** The window shows again (from the tray, a notification, a forwarded launch): the app quits by itself again. */
    private void shownAgain() {
        if (hidden) {
            hidden = false;
            Platform.setImplicitExit(implicitExitBefore);
        }
    }

    /**
     * The tray's view of {@code rows}: waiting on you (the count on the icon) over working (a dot) over idle; the
     * tooltip and the menu's first line say how many of each; then the waiting sessions, at most {@link #MAX_SESSIONS},
     * then Show ADE and Quit Editora. Pure but for the catalog.
     */
    static Menu menu(List<Row> rows) {
        List<Row> waiting = new ArrayList<>();
        int working = 0;
        for (Row r : rows) {
            if (r.waits()) {
                waiting.add(r);
            } else if (r.working()) {
                working++;
            }
        }
        TrayView.State state = !waiting.isEmpty()
                ? TrayView.State.WAITING
                : working > 0 ? TrayView.State.WORKING : TrayView.State.IDLE;
        String status = status(waiting.size(), working);
        List<TrayView.Item> items = new ArrayList<>();
        List<String> sessions = new ArrayList<>();
        items.add(TrayView.Item.note(STATUS, status));
        if (!waiting.isEmpty()) {
            items.add(TrayView.Item.divider());
            for (int i = 0; i < waiting.size() && i < MAX_SESSIONS; i++) {
                Row r = waiting.get(i);
                items.add(TrayView.Item.action(SESSION_BASE + i, title(r.title())));
                sessions.add(r.id());
            }
            if (waiting.size() > MAX_SESSIONS) {
                items.add(TrayView.Item.note(MORE, tr("ade.tray.more", waiting.size() - MAX_SESSIONS)));
            }
        }
        items.add(TrayView.Item.divider());
        items.add(TrayView.Item.action(SHOW, tr("ade.tray.show")));
        items.add(TrayView.Item.action(QUIT, tr("ade.tray.quit")));
        return new Menu(
                new TrayView(state, waiting.size(), tr("ade.tray.tooltip", status), items), List.copyOf(sessions));
    }

    /** The status line: how many sessions wait on you and how many agents work, or that none works. */
    static String status(int waiting, int working) {
        List<String> parts = new ArrayList<>(2);
        if (waiting > 0) {
            parts.add(tr("ade.tray.waiting", waiting));
        }
        if (working > 0) {
            parts.add(tr("ade.tray.working", working));
        }
        return parts.isEmpty() ? tr("ade.tray.idle") : String.join(" · ", parts);
    }

    /** A session's title for the menu: untitled ones named so, long ones cut. Pure but for the catalog. */
    static String title(String title) {
        String t = title.isBlank() ? tr("ade.session.untitled") : title.strip();
        if (t.length() <= MAX_TITLE) {
            return t;
        }
        int end = MAX_TITLE - 1;
        if (Character.isHighSurrogate(t.charAt(end - 1))) {
            end--; // not between the halves of a pair
        }
        return t.substring(0, end).strip() + "…";
    }
}
