package com.editora.editor;

import java.util.regex.Pattern;

import com.editora.i18n.Messages;

/**
 * A command's title as a menu row shows it. The palette needs its category prefixes ("LSP:", "Edit:", "Go:") to
 * group its rows; a menu already says where it is, so a prefix only repeated itself down Code ▸ Refactor ("LSP:
 * Extract Variable") and in the editor's LSP submenu ("LSP ▸ LSP: Go to Definition…" — Java review B14/E3), and a
 * menu that dropped only "LSP:" read half-cleaned beside "Edit: Complete Statement".
 */
public final class MenuTitles {

    /**
     * One or two words and a colon ("LSP:", "Edit:", "Go:", "LSP :" in French, "फ़ाइल:" in Hindi) at the start. A word
     * takes combining marks too: Devanagari writes its vowels as marks, so "फ़ाइल" is not letters alone.
     */
    private static final Pattern PREFIX = Pattern.compile("^[\\p{L}\\p{M}]+(?: [\\p{L}\\p{M}]+)?\\s?:\\s+");

    private MenuTitles() {}

    /** Where a command's own menu title lives: {@code menutitle.<id>} in the catalogs. */
    static final String KEY_PREFIX = "menutitle.";

    /**
     * Command {@code id}'s menu row title: its own {@code menutitle.<id>} when the catalog has one, else {@link
     * #of(String) title} without its prefix. A row whose bare remainder would be one word ("File: Save", "Edit:
     * Occur…", "Tool Window: Project") kept its prefix and read unlike its neighbours (smoke test 2026-11-24), so
     * each of those has a title written for the menu.
     */
    public static String forCommand(String id, String title) {
        String key = KEY_PREFIX + id;
        if (Messages.keys().contains(key)) {
            return Messages.tr(key);
        }
        return of(title);
    }

    /**
     * {@code title} without its category prefix, first letter capitalized ("extraer variable"), when what is
     * left still says what the row does: two words or more, or any "LSP:" row. "Snippet: Insert…" keeps its prefix,
     * which "Insert…" alone would not. Chinese and Japanese put no spaces between words, so there two characters
     * of those scripts make the phrase ("文件: 另存为…" is "另存为…" in the File menu). Pure.
     */
    public static String of(String title) {
        var m = PREFIX.matcher(title);
        if (!m.find() || m.end() >= title.length()) {
            return title;
        }
        String rest = title.substring(m.end()).strip();
        if (!isPhrase(rest) && !title.startsWith("LSP")) { // "LSP: Generate…" is a Code-menu row either way
            return title;
        }
        return Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
    }

    /** More than one word: a space, or two characters of a script written without spaces between its words. */
    private static boolean isPhrase(String rest) {
        return rest.contains(" ")
                || rest.codePoints().filter(MenuTitles::isUnspaced).limit(2).count() == 2;
    }

    private static boolean isUnspaced(int codePoint) {
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA;
    }
}
