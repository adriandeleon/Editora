package com.editora.editops;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The words that can complete the one being typed, taken from the text around it (Emacs' dabbrev, IntelliJ's Cyclic
 * Expand Word): first those before the caret, the nearest first, then those after it, then those of other files. Pure.
 */
public final class WordExpansion {

    /** No more words than this are offered: a prefix of one letter would collect a file's whole vocabulary. */
    static final int MAX = 500;

    private WordExpansion() {}

    /** The start of the word that ends at {@code caret}; {@code caret} itself when there is none. */
    public static int prefixStart(String text, int caret, boolean dollar) {
        int start = caret;
        while (start > 0 && IdentifierChars.isPart(text.charAt(start - 1), dollar)) {
            start--;
        }
        return start;
    }

    /**
     * The words longer than {@code text[start, caret)} that begin with it, without the word the caret is in, in the
     * order to offer them. Case counts; when nothing matches so, words that match with case ignored are offered.
     */
    public static List<String> candidates(String text, int start, int caret, boolean dollar, List<String> others) {
        List<String> exact = candidates(text, start, caret, dollar, others, false);
        return exact.isEmpty() ? candidates(text, start, caret, dollar, others, true) : exact;
    }

    private static List<String> candidates(
            String text, int start, int caret, boolean dollar, List<String> others, boolean ignoreCase) {
        String prefix = text.substring(start, caret);
        Set<String> out = new LinkedHashSet<>();
        if (prefix.isEmpty()) {
            return List.of();
        }
        for (int at = start - 1; at >= 0 && out.size() < MAX; at--) {
            add(out, wordAt(text, at, prefix, dollar, ignoreCase));
        }
        int after = caret;
        while (after < text.length() && IdentifierChars.isPart(text.charAt(after), dollar)) {
            after++; // the rest of the word the caret is in
        }
        forward(out, text, after, prefix, dollar, ignoreCase);
        for (String other : others) {
            forward(out, other, 0, prefix, dollar, ignoreCase);
        }
        return new ArrayList<>(out);
    }

    private static void forward(
            Set<String> out, String text, int from, String prefix, boolean dollar, boolean ignoreCase) {
        for (int at = from; at < text.length() && out.size() < MAX; at++) {
            add(out, wordAt(text, at, prefix, dollar, ignoreCase));
        }
    }

    private static void add(Set<String> out, @Nullable String word) {
        if (word != null) {
            out.add(word);
        }
    }

    /** The word that starts at {@code at}, when it begins with {@code prefix} and is longer; else null. */
    private static @Nullable String wordAt(String text, int at, String prefix, boolean dollar, boolean ignoreCase) {
        if (!text.regionMatches(ignoreCase, at, prefix, 0, prefix.length())
                || (at > 0 && IdentifierChars.isPart(text.charAt(at - 1), dollar))) {
            return null;
        }
        int end = at + prefix.length();
        while (end < text.length() && IdentifierChars.isPart(text.charAt(end), dollar)) {
            end++;
        }
        return end > at + prefix.length() ? text.substring(at, end) : null;
    }
}
