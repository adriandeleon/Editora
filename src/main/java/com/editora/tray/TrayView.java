package com.editora.tray;

import java.util.List;

/**
 * What the tray icon shows: its state (the picture), how many sessions wait on you, its tooltip, and its menu. A value:
 * a backend redraws only when the view it is handed differs from the one it shows.
 *
 * @param state the picture: idle, an agent working, or a session waiting on you
 * @param waiting how many sessions wait on you, drawn on the icon when there are any
 * @param tooltip the icon's tooltip (Windows shows 127 characters of it, which {@link WindowsNotifyIcon} keeps to)
 * @param items the menu, top to bottom
 */
public record TrayView(State state, int waiting, String tooltip, List<Item> items) {

    /** The icon's picture. */
    public enum State {
        /** No agent works and none waits: the app icon alone. */
        IDLE,
        /** An agent's turn is running: the app icon with a dot. */
        WORKING,
        /** A session waits on you: the app icon with the count on an amber badge. */
        WAITING
    }

    /**
     * One line of the menu: an item the user can choose, a line that only says something ({@code enabled} false), or a
     * separator.
     *
     * @param id what {@link Tray.Events#chosen} is told when the item is chosen; above 0 for an item, 0 for a separator
     * @param label the item's text, as it should read (each backend escapes its own mnemonic character)
     */
    public record Item(int id, String label, boolean enabled, boolean separator) {

        /** An item the user can choose. */
        public static Item action(int id, String label) {
            return new Item(id, label, true, false);
        }

        /** A line that says something and cannot be chosen. */
        public static Item note(int id, String label) {
            return new Item(id, label, false, false);
        }

        /** A separator line. */
        public static Item divider() {
            return new Item(0, "", false, true);
        }
    }

    public TrayView {
        items = List.copyOf(items);
        waiting = Math.max(0, waiting);
    }
}
