package com.editora.ui;

import java.lang.ref.WeakReference;

import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.vim.VimCtrlKeys;
import com.editora.vim.VimKeys;
import org.fxmisc.richtext.GenericStyledArea;
import org.jspecify.annotations.Nullable;

/**
 * Vim's motions in a tool window's list, tree or table, as IdeaVim's NERDTree emulation and VS Code users' list
 * bindings have them. Each key becomes the key the control already understands, sent to it, so every tool window
 * keeps its own handling (Enter opens, Right expands):
 *
 * <ul>
 *   <li>{@code j} / {@code k}: Down / Up, with a count ({@code 5j});
 *   <li>{@code h} / {@code l} in a tree or table: Left / Right (collapse or go to the parent, expand or go in);
 *   <li>{@code gg} / {@code G}: the first / last row, and {@code 5G} row 5;
 *   <li>{@code Ctrl-D} / {@code Ctrl-U}: Page Down / Page Up (while normal mode's Control table gives them to Vim);
 *   <li>{@code o}: Enter (open);
 *   <li>{@code /}: the tool window's filter field, when it has one ({@link #FILTER_FIELD}).
 * </ul>
 *
 * Every other key is the tool window's, as without Vim. One per window.
 */
final class VimToolWindows {

    /** Node property: the filter field a list or tree is searched with ({@link FilterFieldNav} sets it). */
    static final String FILTER_FIELD = "editora.filterField";

    /** The count typed so far ({@code 12} of {@code 12j}). */
    private final StringBuilder count = new StringBuilder();
    /** Whether a {@code g} waits for the second of {@code gg}. */
    private boolean pendingG;
    /** The control the count and {@code g} were typed in: another one starts afresh. */
    private WeakReference<Control> pendingIn = new WeakReference<>(null);

    /**
     * The list, tree or table {@code target} is in, or null: also null inside a text field or a text area (the editor,
     * a console), which keep their keys.
     */
    static @Nullable Control listOf(@Nullable EventTarget target) {
        for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
            if (n instanceof TextInputControl || n instanceof GenericStyledArea<?, ?, ?>) {
                return null;
            }
            if (n instanceof ListView<?>
                    || n instanceof TreeView<?>
                    || n instanceof TableView<?>
                    || n instanceof TreeTableView<?>) {
                return (Control) n;
            }
        }
        return null;
    }

    /** The key a control understands for a Vim key, or null when Vim has none for it. Pure. */
    static @Nullable KeyCode codeFor(String key, boolean hasColumnsOrLevels) {
        return switch (key) {
            case "j" -> KeyCode.DOWN;
            case "k" -> KeyCode.UP;
            case "h" -> hasColumnsOrLevels ? KeyCode.LEFT : null;
            case "l" -> hasColumnsOrLevels ? KeyCode.RIGHT : null;
            case "G" -> KeyCode.END;
            case "o" -> KeyCode.ENTER;
            case "<C-d>" -> KeyCode.PAGE_DOWN;
            case "<C-u>" -> KeyCode.PAGE_UP;
            default -> null;
        };
    }

    /** Whether {@code c} has levels to go in and out of, or columns to move between: {@code h} and {@code l} work. */
    private static boolean twoDimensional(Control c) {
        return !(c instanceof ListView<?>);
    }

    /** What is half-typed in a tool window ({@code 5}, {@code g}), for the status bar; empty for nothing. */
    String pending() {
        return count + (pendingG ? "g" : "");
    }

    void clear() {
        count.setLength(0);
        pendingG = false;
    }

    /** A key press in {@code c}: the Control chords and Escape. True when Vim took it. */
    boolean pressed(Control c, @Nullable String key, @Nullable String token, VimCtrlKeys ctrl) {
        if (key == null) {
            return false;
        }
        if (pendingIn.get() != c) {
            clear(); // a count typed in another list is not this one's
            pendingIn = new WeakReference<>(c);
        }
        if (key.equals(VimKeys.ESC)) {
            boolean had = !pending().isEmpty();
            clear();
            return had; // a half-typed count goes; else Escape is the tool window's (back to the editor)
        }
        if ((key.equals("<C-d>") || key.equals("<C-u>"))
                && token != null
                && ctrl.vimOwns(VimCtrlKeys.Group.NORMAL, token)) {
            KeyCode code = codeFor(key, twoDimensional(c));
            if (code != null) {
                repeat(c, code, takeCount(c));
                return true;
            }
        }
        return false;
    }

    /** A character typed in {@code c}. True when Vim took it. */
    boolean typed(Control c, String ch) {
        if (pendingIn.get() != c) {
            clear();
            pendingIn = new WeakReference<>(c);
        }
        if (ch.length() == 1 && Character.isDigit(ch.charAt(0)) && (ch.charAt(0) != '0' || !count.isEmpty())) {
            if (count.length() < 4) {
                count.append(ch);
            }
            pendingG = false;
            return true;
        }
        if (ch.equals("g")) {
            if (pendingG) {
                int n = takeCount(c);
                clear();
                goToRow(c, n == 0 ? 1 : n); // gg, and 5gg: row 5
            } else {
                pendingG = true;
            }
            return true;
        }
        pendingG = false;
        if (ch.equals("/")) {
            clear();
            if (c.getProperties().get(FILTER_FIELD) instanceof TextInputControl field && field.isVisible()) {
                field.requestFocus();
                field.selectAll();
                return true;
            }
            return false;
        }
        if (ch.equals("G")) {
            if (count.isEmpty()) {
                goToRow(c, Integer.MAX_VALUE);
                return true;
            }
            goToRow(c, takeCount(c));
            return true;
        }
        KeyCode code = codeFor(ch, twoDimensional(c));
        if (code == null) {
            clear();
            return false; // the tool window's own key
        }
        int n = takeCount(c);
        repeat(c, code, code == KeyCode.ENTER ? 1 : Math.min(n, 1000));
        return true;
    }

    /** The count typed for this key (1 when none), and the count is gone. */
    private int takeCount(Control c) {
        int n = count.isEmpty() ? 1 : Integer.parseInt(count.toString());
        count.setLength(0);
        return Math.max(1, n);
    }

    private static void repeat(Control c, KeyCode code, int times) {
        for (int i = 0; i < times; i++) {
            send(c, code);
        }
    }

    /** {@code code} pressed in {@code c}, as the keyboard would: the control's own handling takes it. */
    static void send(Control c, KeyCode code) {
        Event.fireEvent(c, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        Event.fireEvent(c, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    }

    /** Row {@code n} (1-based, clamped) selected, focused and scrolled to, as the control's own Home and End do. */
    private static void goToRow(Control c, int n) {
        int rows = rowCount(c);
        if (rows <= 0) {
            return;
        }
        int i = Math.clamp(n, 1, rows) - 1;
        switch (c) {
            case ListView<?> l -> {
                l.getSelectionModel().clearAndSelect(i);
                l.getFocusModel().focus(i);
                l.scrollTo(i);
            }
            case TreeView<?> t -> {
                t.getSelectionModel().clearAndSelect(i);
                t.getFocusModel().focus(i);
                t.scrollTo(i);
            }
            case TableView<?> t -> {
                t.getSelectionModel().clearAndSelect(i);
                t.getFocusModel().focus(i);
                t.scrollTo(i);
            }
            case TreeTableView<?> t -> {
                t.getSelectionModel().clearAndSelect(i);
                t.getFocusModel().focus(i);
                t.scrollTo(i);
            }
            default -> {}
        }
    }

    private static int rowCount(Control c) {
        return switch (c) {
            case ListView<?> l -> l.getItems().size();
            case TreeView<?> t -> t.getExpandedItemCount();
            case TableView<?> t -> t.getItems().size();
            case TreeTableView<?> t -> t.getExpandedItemCount();
            default -> 0;
        };
    }
}
