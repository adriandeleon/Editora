package com.editora.tray;

import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;

/**
 * Makes this platform's tray: {@link LinuxStatusNotifier}, {@link WindowsNotifyIcon} or {@link MacStatusItem}. A tray
 * that cannot be had is an ordinary outcome (stock GNOME Shell without the AppIndicator extension has no tray), said
 * in the log and through {@link Tray.Events#availability}; the ADE works without one, and closing its window then
 * closes it.
 */
public final class Trays {

    private static final Logger LOG = Logger.getLogger(Trays.class.getName());

    /** A system property: {@code off} makes no tray (the tests set it, so no test puts an icon in the developer's). */
    public static final String PROPERTY = "editora.tray";

    private Trays() {}

    /**
     * This platform's tray, reporting to {@code events}, or null when there can be none here (no libsystemd, tray
     * turned off by {@link #PROPERTY}, native access refused); {@code events} is then told why. Call on the FX thread:
     * on macOS the icon is made there, at once; elsewhere the backend's own thread makes it and reports whether the
     * desktop took it.
     */
    public static @Nullable Tray create(Tray.Events events) {
        if ("off".equals(System.getProperty(PROPERTY))) {
            events.availability(false, "turned off (" + PROPERTY + "=off)");
            return null;
        }
        try {
            return switch (Os.current()) {
                case LINUX -> LinuxStatusNotifier.start(events, null);
                case WINDOWS -> WindowsNotifyIcon.start(events);
                case MAC -> MacStatusItem.create(events);
            };
        } catch (Exception | LinkageError e) {
            // No libsystemd, an AppKit or a user32 that refuses: no tray, said once.
            String reason = e.getMessage() == null ? e.toString() : e.getMessage();
            LOG.log(Level.INFO, "No tray icon: " + reason, e);
            events.availability(false, reason);
            return null;
        }
    }
}
