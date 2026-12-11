package com.editora.ui;

import java.util.EnumMap;
import java.util.Map;

import javafx.scene.input.KeyCode;

import com.editora.browser.BrowserTab;
import org.jspecify.annotations.Nullable;

/**
 * What a key typed into the Preview pane's page is to the browser (docs/ade-browser.md, "The Preview pane"): its DOM
 * {@code key} and {@code code}, its Windows virtual key code, and the text it types. Pure.
 *
 * <p>A printable character goes as the {@code KEY_TYPED} event's character, typed with a key down that carries it, so
 * the page sees {@code keydown}, {@code input} and {@code keyup} with whatever layout and dead keys the system applied.
 * A key that types nothing (Enter, arrows, Backspace, F-keys) and a shortcut (Ctrl+A) go as raw key downs and ups from
 * {@code KEY_PRESSED} and {@code KEY_RELEASED}; the browser does what it does with them.
 */
final class AdePreviewKeys {

    private AdePreviewKeys() {}

    /** A key's DOM key, DOM code and virtual key code. */
    record Named(String key, String code, int keyCode) {}

    private static final Map<KeyCode, Named> SPECIAL = new EnumMap<>(KeyCode.class);

    static {
        special(KeyCode.ENTER, "Enter", "Enter", 13);
        special(KeyCode.TAB, "Tab", "Tab", 9);
        special(KeyCode.BACK_SPACE, "Backspace", "Backspace", 8);
        special(KeyCode.ESCAPE, "Escape", "Escape", 27);
        special(KeyCode.DELETE, "Delete", "Delete", 46);
        special(KeyCode.INSERT, "Insert", "Insert", 45);
        special(KeyCode.HOME, "Home", "Home", 36);
        special(KeyCode.END, "End", "End", 35);
        special(KeyCode.PAGE_UP, "PageUp", "PageUp", 33);
        special(KeyCode.PAGE_DOWN, "PageDown", "PageDown", 34);
        special(KeyCode.LEFT, "ArrowLeft", "ArrowLeft", 37);
        special(KeyCode.UP, "ArrowUp", "ArrowUp", 38);
        special(KeyCode.RIGHT, "ArrowRight", "ArrowRight", 39);
        special(KeyCode.DOWN, "ArrowDown", "ArrowDown", 40);
        KeyCode[] f = {
            KeyCode.F1,
            KeyCode.F2,
            KeyCode.F3,
            KeyCode.F4,
            KeyCode.F5,
            KeyCode.F6,
            KeyCode.F7,
            KeyCode.F8,
            KeyCode.F9,
            KeyCode.F10,
            KeyCode.F11,
            KeyCode.F12
        };
        for (int i = 0; i < f.length; i++) {
            special(f[i], "F" + (i + 1), "F" + (i + 1), 112 + i);
        }
    }

    private static void special(KeyCode fx, String key, String code, int keyCode) {
        SPECIAL.put(fx, new Named(key, code, keyCode));
    }

    /** The CDP modifier bits of a key or mouse event's modifiers. */
    static int modifiers(boolean alt, boolean ctrl, boolean meta, boolean shift) {
        return (alt ? BrowserTab.ALT : 0)
                | (ctrl ? BrowserTab.CTRL : 0)
                | (meta ? BrowserTab.META : 0)
                | (shift ? BrowserTab.SHIFT : 0);
    }

    /**
     * The raw key down or up of {@code code} with {@code modifiers}, or null when the key is left to its {@code
     * KEY_TYPED} character: a printable key with no Ctrl, Alt or Meta held, or a modifier key alone. Enter types a
     * carriage return, as a browser's own Enter does (a form submits, a text area breaks the line).
     */
    static BrowserTab.@Nullable KeyEvent raw(KeyCode code, boolean down, int modifiers) {
        Named special = SPECIAL.get(code);
        if (special != null) {
            String text = down && code == KeyCode.ENTER && (modifiers & ~BrowserTab.SHIFT) == 0 ? "\r" : "";
            return new BrowserTab.KeyEvent(down, special.key(), special.code(), special.keyCode(), text, modifiers);
        }
        boolean shortcut = (modifiers & (BrowserTab.CTRL | BrowserTab.ALT | BrowserTab.META)) != 0;
        Named plain = shortcut ? plain(code, (modifiers & BrowserTab.SHIFT) != 0) : null;
        return plain == null
                ? null
                : new BrowserTab.KeyEvent(down, plain.key(), plain.code(), plain.keyCode(), "", modifiers);
    }

    /** A letter or digit key as a shortcut sends it ({@code Ctrl+A}: key "a", code "KeyA", 65), or null. */
    static @Nullable Named plain(KeyCode code, boolean shift) {
        if (code.isLetterKey()) {
            String name = code.getName();
            String key = shift ? name.toUpperCase(java.util.Locale.ROOT) : name.toLowerCase(java.util.Locale.ROOT);
            return new Named(
                    key,
                    "Key" + name.toUpperCase(java.util.Locale.ROOT),
                    name.toUpperCase(java.util.Locale.ROOT).charAt(0));
        }
        if (code.isDigitKey() && !code.isKeypadKey()) {
            String digit = code.getName();
            return new Named(digit, "Digit" + digit, '0' + Integer.parseInt(digit));
        }
        return null;
    }

    /**
     * The key down that types {@code character} (a {@code KEY_TYPED} event's), or null when it types nothing (a
     * control character: those came as raw keys). Its code is the letter's or digit's when it is one; else the page
     * sees only the key and the text, as for a character an input method typed.
     */
    static BrowserTab.@Nullable KeyEvent typed(String character, int modifiers) {
        if (character.isEmpty() || character.codePointAt(0) < 0x20 || character.codePointAt(0) == 0x7f) {
            return null;
        }
        int c = character.codePointAt(0);
        String code = "";
        int keyCode = 0;
        if (Character.charCount(c) == character.length() && c < 0x80) {
            if (Character.isLetter(c)) {
                char upper = Character.toUpperCase((char) c);
                code = "Key" + upper;
                keyCode = upper;
            } else if (Character.isDigit(c)) {
                code = "Digit" + (char) c;
                keyCode = c;
            } else if (c == ' ') {
                code = "Space";
                keyCode = 32;
            }
        }
        return new BrowserTab.KeyEvent(true, character, code, keyCode, character, modifiers & BrowserTab.SHIFT);
    }

    /** The key up after {@link #typed}. */
    static BrowserTab.KeyEvent up(BrowserTab.KeyEvent typed) {
        return new BrowserTab.KeyEvent(false, typed.key(), typed.code(), typed.keyCode(), "", typed.modifiers());
    }
}
