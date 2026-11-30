package com.editora.vim;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * Keys as the engine sees them: one string per key. A printable key is its character ({@code "d"}, {@code "$"},
 * {@code "<"}); any other key is in Vim's notation, {@code "<Esc>"}, {@code "<CR>"}, {@code "<BS>"}, {@code "<Tab>"},
 * {@code "<Del>"}, the arrows, and {@code "<C-x>"} for Control with a lowercase letter or {@code [}. Pure.
 */
public final class VimKeys {

    private VimKeys() {}

    public static final String ESC = "<Esc>";
    public static final String CR = "<CR>";
    public static final String BS = "<BS>";
    public static final String TAB = "<Tab>";
    public static final String DEL = "<Del>";
    public static final String LEFT = "<Left>";
    public static final String RIGHT = "<Right>";
    public static final String UP = "<Up>";
    public static final String DOWN = "<Down>";
    public static final String HOME = "<Home>";
    public static final String END = "<End>";

    /** Names Vim's notation accepts, lowercased, mapped to the engine's spelling. */
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("esc", ESC),
            Map.entry("cr", CR),
            Map.entry("enter", CR),
            Map.entry("return", CR),
            Map.entry("bs", BS),
            Map.entry("tab", TAB),
            Map.entry("del", DEL),
            Map.entry("left", LEFT),
            Map.entry("right", RIGHT),
            Map.entry("up", UP),
            Map.entry("down", DOWN),
            Map.entry("home", HOME),
            Map.entry("end", END),
            Map.entry("space", " "),
            Map.entry("lt", "<"),
            Map.entry("bar", "|"),
            Map.entry("bslash", "\\"));

    /** Control with {@code c}: {@code "<C-r>"}. {@code c} is lowercased; {@code <C-[>} is Escape. */
    public static String ctrl(char c) {
        char lower = Character.toLowerCase(c);
        return lower == '[' ? ESC : "<C-" + lower + ">";
    }

    /** Whether {@code key} is a single printable character. */
    public static boolean printable(String key) {
        return key.length() == 1 || (key.length() == 2 && Character.isSurrogatePair(key.charAt(0), key.charAt(1)));
    }

    /** The character of a printable key, else -1. */
    public static int charOf(String key) {
        return printable(key) ? key.codePointAt(0) : -1;
    }

    /**
     * Splits Vim key notation into keys: {@code "d2w<Esc>"} → {@code d, 2, w, <Esc>}. An unknown {@code <…>} is
     * taken literally, a character at a time, as Vim does.
     */
    public static List<String> parse(String notation) {
        List<String> keys = new ArrayList<>();
        int i = 0;
        while (i < notation.length()) {
            char c = notation.charAt(i);
            if (c == '<') {
                int close = notation.indexOf('>', i + 1);
                if (close > i + 1) {
                    String key = named(notation.substring(i + 1, close));
                    if (key != null) {
                        keys.add(key);
                        i = close + 1;
                        continue;
                    }
                }
            }
            int cp = notation.codePointAt(i);
            keys.add(new String(Character.toChars(cp)));
            i += Character.charCount(cp);
        }
        return keys;
    }

    /** The key a {@code <name>} stands for, or null when Vim would not know it. */
    static @Nullable String named(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        String known = NAMES.get(lower);
        if (known != null) {
            return known;
        }
        if ((lower.startsWith("c-") || lower.startsWith("ctrl-")) && lower.length() == lower.indexOf('-') + 2) {
            return ctrl(lower.charAt(lower.length() - 1));
        }
        return other(name);
    }

    /** Names Vim knows that are keys of their own, here one key each (a mapping can name them, nothing types them). */
    private static final java.util.Set<String> OTHER = java.util.Set.of(
            "plug",
            "sid",
            "nop",
            "pageup",
            "pagedown",
            "insert",
            "help",
            "undo",
            "nul",
            "nl",
            "ff",
            "kplus",
            "kminus",
            "kmultiply",
            "kdivide",
            "kenter",
            "kpoint",
            "khome",
            "kend",
            "kpageup",
            "kpagedown",
            "leftmouse",
            "rightmouse",
            "middlemouse",
            "scrollwheelup",
            "scrollwheeldown",
            "mouse",
            "cmd",
            "action");

    /**
     * {@code <F5>}, {@code <S-Tab>}, {@code <M-j>} / {@code <A-j>}, {@code <C-S-x>}, {@code <Plug>}, {@code <SID>}
     * and the other names Vim knows, as one key ({@code <M-j>}: modifiers upper-case, {@code A} as {@code M}); null
     * for a name Vim does not know, which is then taken a character at a time.
     */
    private static @Nullable String other(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (OTHER.contains(lower)) {
            return "<"
                    + switch (lower) {
                        case "plug" -> "Plug";
                        case "sid" -> "SID";
                        case "nop" -> "Nop";
                        case "pageup" -> "PageUp";
                        case "pagedown" -> "PageDown";
                        default -> name;
                    }
                    + ">";
        }
        if (lower.matches("f([1-9]|[1-2][0-9]|3[0-7])")) {
            return "<F" + lower.substring(1) + ">";
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("((?:[csmad]-)+)(.+)").matcher(lower);
        if (!m.matches()) {
            return null;
        }
        String key = m.group(2);
        String base = key.length() == 1
                ? name.substring(name.length() - 1)
                : NAMES.containsKey(key) || OTHER.contains(key) || key.matches("f\\d+") ? key : null;
        if (base == null) {
            return null;
        }
        StringBuilder mods = new StringBuilder();
        for (String mod : m.group(1).split("-")) {
            String up = mod.equals("a") ? "M" : mod.toUpperCase(Locale.ROOT);
            if (mods.indexOf(up + "-") < 0) {
                mods.append(up).append('-');
            }
        }
        String keyName = base.length() == 1 ? base : Character.toUpperCase(base.charAt(0)) + base.substring(1);
        return "<" + mods + keyName + ">";
    }

    /** The keys written back in notation, so that {@link #parse} reads them again ({@code <} becomes {@code <lt>}). */
    public static String render(List<String> keys) {
        StringBuilder out = new StringBuilder();
        for (String key : keys) {
            out.append("<".equals(key) ? "<lt>" : key);
        }
        return out.toString();
    }
}
