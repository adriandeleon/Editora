package com.editora.tray;

/**
 * An icon in the system tray (the menu bar on macOS). Made by {@link Trays#create}; called on the FX thread, which on
 * macOS is AppKit's main thread. A backend whose work belongs on a thread of its own (the session bus, the Windows
 * message loop) hands it there and returns at once, so no call here waits on the desktop.
 */
public interface Tray {

    /**
     * What the tray tells its owner, on the backend's own thread (the FX thread on macOS): the owner moves it to the
     * FX thread.
     */
    interface Events {
        /** The icon itself was clicked (Linux and Windows; on macOS a click opens the menu). */
        void activated();

        /** Menu item {@code id} was chosen. */
        void chosen(int id);

        /**
         * Whether the tray is on screen: true once the desktop took the icon (and again after a desktop restart gave
         * it back), false when it refused or went away, with the reason in words for the log.
         */
        void availability(boolean available, String reason);
    }

    /** Shows {@code view}: the picture, the tooltip and the menu. Nothing when it is the view shown already. */
    void show(TrayView view);

    /** Removes the icon. The tray is dead afterwards. */
    void dispose();

    /** The backend's name, for the log and the tests: {@code sni}, {@code win32} or {@code appkit}. */
    String backend();
}
