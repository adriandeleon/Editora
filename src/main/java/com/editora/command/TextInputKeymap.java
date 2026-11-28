package com.editora.command;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;

import com.editora.editops.EmacsEdits;
import org.jspecify.annotations.Nullable;

/**
 * Brings the user's configured keybindings (Emacs today) to a plain {@link TextInputControl} — the note
 * editor's {@code TextArea}, and any other dialog text field. Such controls live in their own dialog scene
 * where the global {@link KeyDispatcher} isn't installed, so without this only JavaFX's built-in bindings
 * work (and chords like {@code C-a} mean "select all" rather than Emacs "line start").
 *
 * <p>A {@code KEY_PRESSED} filter builds the same chord token the dispatcher uses, resolves it through the
 * {@link KeymapManager}, and runs the matching caret-movement / basic-edit action (the {@code nav.*} and a
 * few {@code edit.*} command ids), consuming the event so the default binding doesn't also fire. Unmapped
 * keys fall through, so ordinary typing and Tab/Enter/Esc keep working. The caret math is pure and
 * unit-tested ({@link #lineStart}/{@link #lineEnd}/{@link #lineUp}/{@link #lineDown}/{@link #backToIndentation}).
 */
public final class TextInputKeymap {

    private static final Map<String, Consumer<TextInputControl>> ACTIONS = actions();

    /** The {@link #ACTIONS} that do not change the text: caret motion, copy and select all. */
    private static final Map<String, Consumer<TextInputControl>> READ_ONLY_ACTIONS = readOnly(ACTIONS);

    /**
     * The single app-wide {@link KeymapManager} (one instance, reloaded in place on a keymap switch — see
     * {@code WindowManager.reloadSharedKeymap}), set once at startup so generic popup text fields can install
     * Emacs bindings via {@link #installShared} without threading the keymap through their constructors.
     */
    private static volatile @Nullable KeymapManager shared;

    private TextInputKeymap() {}

    /** Registers the app-wide keymap used by {@link #installShared}. Call once at startup. */
    public static void setShared(KeymapManager keymap) {
        shared = keymap;
    }

    /** The app-wide keymap registered by {@link #setShared}, or null before startup has set it. Also read by
     *  {@code com.editora.ui.ConsoleNav}, the {@code CodeArea} analogue of this class. */
    public static @Nullable KeymapManager sharedKeymap() {
        return shared;
    }

    /** Installs the shared configured-keymap bindings on {@code control} (no-op until {@link #setShared}). */
    public static void installShared(TextInputControl control) {
        install(control, shared);
    }

    /**
     * As {@link #installShared}, for a read-only text area (the HTTP response view's headers): caret motion, copy
     * and select all only. The editing actions change the text through the API, which a non-editable control
     * does not refuse, so {@code C-k} would have deleted a header line from the view.
     */
    public static void installSharedReadOnly(TextInputControl control) {
        install(control, shared, KeymapManager.isMac(), READ_ONLY_ACTIONS);
    }

    /** Installs configured-keymap caret movement + basic editing on {@code control}. */
    public static void install(TextInputControl control, @Nullable KeymapManager keymap) {
        install(control, keymap, KeymapManager.isMac());
    }

    /** Package-visible variant with an explicit platform flag so tests don't depend on the host OS. */
    static void install(TextInputControl control, @Nullable KeymapManager keymap, boolean mac) {
        install(control, keymap, mac, ACTIONS);
    }

    private static void install(
            TextInputControl control,
            @Nullable KeymapManager keymap,
            boolean mac,
            Map<String, Consumer<TextInputControl>> actions) {
        if (control == null || keymap == null) {
            return;
        }
        boolean[] consumed = {false};
        control.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            consumed[0] = false;
            if (e.isConsumed()) {
                // An earlier filter (e.g. a picker's list navigation) already claimed this chord. Its typed
                // character is that chord's by-product all the same: on macOS Option-V (page up in a picker)
                // also emits "√", which would otherwise be typed into the query and re-run the search.
                consumed[0] = true;
                return;
            }
            String token = KeyDispatcher.chord(e);
            if (token == null) {
                return;
            }
            Consumer<TextInputControl> action = actions.get(keymap.commandFor(token));
            if (action != null) {
                action.accept(control);
                e.consume();
                consumed[0] = true;
            }
        });
        control.addEventFilter(KeyEvent.KEY_TYPED, e -> {
            if (swallowTyped(consumed[0], mac, e.isMetaDown(), e.isControlDown())) {
                e.consume();
            }
            consumed[0] = false;
        });
        // A handled chord that produces no KEY_TYPED at all (Control/Command shortcuts, notably on macOS)
        // must not leave the flag set to eat the next ordinary character.
        control.addEventFilter(KeyEvent.KEY_RELEASED, e -> consumed[0] = false);
    }

    /**
     * Whether a {@code KEY_TYPED} aimed at a text field is dropped instead of typed.
     *
     * <p>The character that pairs with a press this keymap handled always is (macOS Option-f also emits
     * "ƒ"). On macOS a character typed with Command or Control held is a shortcut's by-product, never text.
     * <b>Option on its own is not a reason</b>: it is how {@code @ [ ] { } | \ ~} are typed on German and
     * Spanish Mac layouts, and swallowing every Option character — as this and five pickers once did — made
     * those untypable in every picker and prompt. The same rule as {@link KeyDispatcher#handleTyped}. Pure —
     * tested.
     */
    public static boolean swallowTyped(boolean pressHandled, boolean mac, boolean commandDown, boolean controlDown) {
        return pressHandled || (mac && (commandDown || controlDown));
    }

    private static Map<String, Consumer<TextInputControl>> actions() {
        Map<String, Consumer<TextInputControl>> m = new HashMap<>();
        // The control's own motion steps a whole character; caret + 1 stopped inside a surrogate pair.
        m.put("nav.charForward", TextInputControl::forward);
        m.put("nav.charBackward", TextInputControl::backward);
        m.put("nav.lineStart", c -> c.positionCaret(lineStart(c.getText(), c.getCaretPosition())));
        m.put("nav.lineEnd", c -> c.positionCaret(lineEnd(c.getText(), c.getCaretPosition())));
        m.put("nav.lineDown", c -> c.positionCaret(lineDown(c.getText(), c.getCaretPosition())));
        m.put("nav.lineUp", c -> c.positionCaret(lineUp(c.getText(), c.getCaretPosition())));
        m.put("nav.backToIndentation", c -> c.positionCaret(backToIndentation(c.getText(), c.getCaretPosition())));
        m.put("nav.wordForward", TextInputControl::endOfNextWord);
        m.put("nav.wordBackward", TextInputControl::previousWord);
        m.put("nav.docStart", c -> c.positionCaret(0));
        m.put("nav.docEnd", c -> c.positionCaret(c.getLength()));
        m.put("edit.deleteChar", TextInputKeymap::deleteChar);
        m.put("edit.killLine", TextInputKeymap::killLine);
        m.put("edit.killWord", c -> {
            c.selectEndOfNextWord();
            c.replaceSelection("");
        });
        m.put("edit.backwardKillWord", TextInputKeymap::backwardKillWord);
        m.put("edit.cut", TextInputControl::cut);
        m.put("edit.copy", TextInputControl::copy);
        m.put("edit.paste", TextInputControl::paste);
        m.put("edit.selectAll", TextInputControl::selectAll);
        m.put("edit.undo", c -> {
            if (c.isUndoable()) {
                c.undo();
            }
        });
        m.put("edit.redo", c -> {
            if (c.isRedoable()) {
                c.redo();
            }
        });
        return m;
    }

    /** {@code all} without the actions that edit: {@code nav.*}, {@code edit.copy}, {@code edit.selectAll}. Pure. */
    static Map<String, Consumer<TextInputControl>> readOnly(Map<String, Consumer<TextInputControl>> all) {
        Map<String, Consumer<TextInputControl>> m = new HashMap<>();
        all.forEach((id, action) -> {
            if (id.startsWith("nav.") || id.equals("edit.copy") || id.equals("edit.selectAll")) {
                m.put(id, action);
            }
        });
        return Collections.unmodifiableMap(m); // a HashMap: looking up an unbound chord's null id is fine
    }

    private static void deleteChar(TextInputControl c) {
        if (c.getSelection().getLength() > 0) {
            c.replaceSelection("");
        } else if (c.getCaretPosition() < c.getLength()) {
            c.deleteText(c.getCaretPosition(), c.getCaretPosition() + 1);
        }
    }

    /**
     * {@code M-DEL}: delete the word before the caret, with the editor's word rule ({@link
     * EmacsEdits#backwardKillWord}) — so in a path field {@code /home/adl/src/} loses {@code src/}, not the
     * whole path.
     */
    private static void backwardKillWord(TextInputControl c) {
        EmacsEdits.Edit edit = EmacsEdits.backwardKillWord(c.getText(), c.getCaretPosition());
        if (edit != null) {
            c.deleteText(edit.from(), edit.to());
        }
    }

    private static void killLine(TextInputControl c) {
        String t = c.getText();
        int p = c.getCaretPosition();
        int le = lineEnd(t, p);
        if (le > p) {
            c.deleteText(p, le); // kill to end of line
        } else if (p < t.length()) {
            c.deleteText(p, p + 1); // already at line end → delete the line break
        }
    }

    // ---- pure caret math (unit-tested) ----

    /** Offset of the first character of the line containing {@code caret}. */
    public static int lineStart(String text, int caret) {
        int c = clamp(caret, text);
        return text.lastIndexOf('\n', c - 1) + 1;
    }

    /** Offset just before the line break ending {@code caret}'s line (or end of text). */
    public static int lineEnd(String text, int caret) {
        int i = text.indexOf('\n', clamp(caret, text));
        return i < 0 ? text.length() : i;
    }

    /** Offset of the first non-whitespace character of {@code caret}'s line (Emacs {@code M-m}). */
    public static int backToIndentation(String text, int caret) {
        int i = lineStart(text, caret);
        while (i < text.length() && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
            i++;
        }
        return i;
    }

    /** Same column on the next line (clamped to that line's length); end of text on the last line. */
    public static int lineDown(String text, int caret) {
        int c = clamp(caret, text);
        int col = c - lineStart(text, c);
        int le = lineEnd(text, c);
        if (le >= text.length()) {
            return text.length();
        }
        int nextStart = le + 1;
        return Math.min(nextStart + col, lineEnd(text, nextStart));
    }

    /** Same column on the previous line (clamped); start of text on the first line. */
    public static int lineUp(String text, int caret) {
        int c = clamp(caret, text);
        int ls = lineStart(text, c);
        if (ls == 0) {
            return 0;
        }
        int col = c - ls;
        int prevEnd = ls - 1;
        return Math.min(lineStart(text, prevEnd) + col, prevEnd);
    }

    private static int clamp(int caret, String text) {
        return Math.max(0, Math.min(caret, text.length()));
    }
}
