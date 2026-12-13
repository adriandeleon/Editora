package com.editora.badge;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;

/**
 * The app icon's badge: how many agent sessions wait on you, summed over every window that reports them, on the dock
 * or taskbar icon (docs/ade-sessions.md, "The app icon's badge"), as Claude Code Desktop shows it. On Linux a
 * {@code com.canonical.Unity.LauncherEntry} count ({@link LinuxLauncherEntry}: Ubuntu's dock, Dash to Dock, KDE's
 * task manager and Plank draw it; plain GNOME Shell does not); on macOS the dock tile's badge label
 * ({@link MacDockBadge}). Windows has no number on a taskbar button, so there a window whose count grows while it is
 * not in front flashes its taskbar button until it is ({@link WindowsTaskbarFlash}); its title says the count already.
 *
 * <p>Called on the FX thread. The badge changes only when the total does, so a window that reports the same count
 * again costs nothing. The OS calls are bound on first use, so a run with nothing waiting pays nothing; on Linux they
 * run on one daemon thread, {@value #THREAD}, which keeps the session-bus connection the badge belongs to (a dock
 * drops a sender's badge when its connection goes, so the badge also goes when the app ends, however it ends); on
 * macOS on the FX thread, which is AppKit's main thread. A call that fails never reaches the caller: the first failure
 * is logged once at INFO, later ones at FINE, and the badge is simply not shown.
 */
public final class AppBadge {

    private static final Logger LOG = Logger.getLogger(AppBadge.class.getName());

    /** A system property: {@code off} shows nothing (the tests set it, so no test badges the developer's dock). */
    public static final String PROPERTY = "editora.appBadge";

    /**
     * A system property naming the desktop entry the Linux badge is for; {@value #DEFAULT_DESKTOP_ID}, the installed
     * package's (packaging/linux), by default.
     */
    public static final String DESKTOP_ID_PROPERTY = "editora.desktopId";

    /** The installed package's desktop entry, which the running window is bound to by its WM class. */
    static final String DEFAULT_DESKTOP_ID = "editora-Editora.desktop";

    /** The name of the thread that makes every Linux call. */
    static final String THREAD = "editora-app-badge";

    /** One OS's badge. Called on the badge's executor only. */
    interface Badge {
        /** Shows {@code count} on the app icon; none at 0. Throws when the OS refuses. */
        void show(int count) throws Exception;
    }

    /** Binds an OS's calls; throws when they are missing or native access is refused. */
    @FunctionalInterface
    interface Binder {
        Badge bind() throws Exception;
    }

    /** Draws the eye to the window titled {@code title}, which is not in front. FX thread. */
    @FunctionalInterface
    interface Attention {
        void ask(String title) throws Exception;
    }

    private static @Nullable AppBadge app;

    private final String platform;
    private final Binder binder;
    private final Executor executor;
    private final @Nullable Attention attention;
    private final Map<Object, Integer> counts = new IdentityHashMap<>();
    /** The total last handed to the executor. */
    private int total;

    // The executor's state.
    private @Nullable Badge badge;
    private boolean unbound;
    private boolean logged;
    private int shown;

    AppBadge(String platform, Binder binder, Executor executor, @Nullable Attention attention) {
        this.platform = platform;
        this.binder = binder;
        this.executor = executor;
        this.attention = attention;
    }

    /** The app's badge, for the OS this run behaves as ({@link Os#current}); one that does nothing when off. */
    public static synchronized AppBadge get() {
        AppBadge made = app;
        if (made == null) {
            made = "off".equals(System.getProperty(PROPERTY)) ? none() : forOs(Os.current());
            app = made;
        }
        return made;
    }

    /** A badge that shows nothing. */
    static AppBadge none() {
        return new AppBadge("none", () -> count -> {}, Runnable::run, null);
    }

    /** The badge for {@code os}. */
    static AppBadge forOs(Os.Kind os) {
        return switch (os) {
            case LINUX ->
                new AppBadge(
                        "LauncherEntry",
                        () -> LinuxLauncherEntry.bind(desktopId(System.getProperty(DESKTOP_ID_PROPERTY))),
                        Executors.newSingleThreadExecutor(r -> {
                            Thread t = new Thread(r, THREAD);
                            t.setDaemon(true);
                            return t;
                        }),
                        null);
            case MAC -> new AppBadge("NSDockTile", MacDockBadge::bind, Platform::runLater, null);
            case WINDOWS -> new AppBadge("FlashWindowEx", () -> count -> {}, Runnable::run, WindowsTaskbarFlash::flash);
        };
    }

    /** What this badge calls: {@code LauncherEntry}, {@code NSDockTile}, {@code FlashWindowEx}, or {@code none}. */
    public String platform() {
        return platform;
    }

    /**
     * Window {@code owner} has {@code count} sessions waiting on you now. The icon shows every window's together; when
     * this window's count grew while it is not {@code inFront}, the window titled {@code title} asks for attention
     * where the OS has no badge (Windows). FX thread.
     */
    public void waiting(Object owner, int count, boolean inFront, String title) {
        int before = count(owner);
        if (count > 0) {
            counts.put(owner, count);
        } else {
            counts.remove(owner);
        }
        int now = 0;
        for (int c : counts.values()) {
            now += c;
        }
        if (now != total) {
            total = now;
            int send = now;
            executor.execute(() -> apply(send));
        }
        Attention ask = attention;
        if (ask != null && count > before && !inFront && !title.isEmpty()) {
            try {
                ask.ask(title);
            } catch (Exception | LinkageError e) {
                failed("could not ask for attention", e);
            }
        }
    }

    /** Window {@code owner} closed: its sessions leave the badge. FX thread. */
    public void gone(Object owner) {
        waiting(owner, 0, true, "");
    }

    /** The count window {@code owner} reported last; 0 for none. */
    int count(Object owner) {
        Integer c = counts.get(owner);
        return c == null ? 0 : c;
    }

    /** The total the icon shows, or is about to. */
    public int total() {
        return total;
    }

    private void apply(int count) {
        if (count == shown) {
            return;
        }
        Badge bound = bind();
        if (bound == null) {
            return;
        }
        try {
            bound.show(count);
            shown = count;
        } catch (Exception | LinkageError e) {
            failed("the OS did not take the badge", e);
        }
    }

    private @Nullable Badge bind() {
        Badge bound = badge;
        if (bound != null || unbound) {
            return bound;
        }
        try {
            bound = binder.bind();
            badge = bound;
            return bound;
        } catch (Exception | LinkageError e) {
            // A missing library, no session bus, or IllegalCallerException when native access is denied.
            unbound = true;
            failed("the OS calls are unavailable, so the app icon shows no count", e);
            return null;
        }
    }

    private void failed(String what, Throwable e) {
        Level level = logged ? Level.FINE : Level.INFO;
        logged = true;
        LOG.log(level, "App badge (" + platform + "): " + what + ": " + e, e);
    }

    /** The count the OS shows now. For tests: call after {@link #drain}. */
    int shown() {
        return shown;
    }

    /** Waits until every call asked so far has run. For tests. */
    void drain() throws InterruptedException, ExecutionException, TimeoutException {
        CompletableFuture.runAsync(() -> {}, executor).get(30, TimeUnit.SECONDS);
    }

    /** The dock's words for {@code count}: none at 0, "99+" past 99, as docks draw a short badge. Pure. */
    static @Nullable String label(int count) {
        if (count <= 0) {
            return null;
        }
        return count > 99 ? "99+" : String.valueOf(count);
    }

    /**
     * The desktop entry the badge names: {@code id} when it is a desktop file's name (letters, digits, {@code .},
     * {@code _}, {@code -}, ending in {@code .desktop}), else {@value #DEFAULT_DESKTOP_ID}. Pure.
     */
    static String desktopId(@Nullable String id) {
        return id != null && id.matches("[A-Za-z0-9._-]+\\.desktop") ? id : DEFAULT_DESKTOP_ID;
    }
}
