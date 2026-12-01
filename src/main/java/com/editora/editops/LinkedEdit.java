package com.editora.editops;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.jspecify.annotations.Nullable;

/**
 * Linked editing (LSP {@code textDocument/linkedEditingRange}), the pure part: a language server names ranges that
 * are edited together — an opening and a closing tag's names, in HTML, JSX/TSX, Vue, Svelte, Astro, XML — and an
 * edit inside one of them is repeated in the others. Offsets are document offsets, ends exclusive.
 *
 * <p>An edit that does not lie wholly inside one range, or that leaves the range's text no longer matching the
 * server's word pattern (a space typed after the name), ends the link, as in VS Code.
 */
public final class LinkedEdit {

    /** Longest linked range taken from a server: tag names are short, and each range's text is read to check it. */
    public static final int MAX_RANGE = 1024;

    /**
     * The word pattern used when the server sends none (the HTML server never does): a tag name's characters, as
     * the TypeScript server's own pattern, plus the rest of XML's name characters. Empty matches, so deleting a whole
     * name keeps the link and a name typed back in renames the pair again.
     */
    static final String DEFAULT_WORD = "[\\p{L}\\p{N}:\\-._$]*";

    private static final Pattern DEFAULT_WORD_PATTERN = Pattern.compile(DEFAULT_WORD);

    private LinkedEdit() {}

    /** One linked range, document offsets, {@code end} exclusive. */
    public record Range(int start, int end) {
        public int length() {
            return end - start;
        }
    }

    /** One edit to make to mirror the user's: replace {@code [from, to)} with {@code text}. */
    public record Mirror(int from, int to, String text) {}

    /**
     * The follow-up of an edit inside the linked ranges.
     *
     * @param mirrors    the edits to make, last range first, so that each is in the coordinates of the document as the
     *                   ones before it left it
     * @param ranges     the linked ranges once every mirror has been made
     * @param shiftCaret how far a caret inside the edited range moves once every mirror has been made: the growth of
     *                   the ranges before it
     */
    public record Plan(List<Mirror> mirrors, List<Range> ranges, int shiftCaret) {}

    /** How far back from the caret {@link #inTagName} looks: a tag name longer than this is not asked about. */
    public static final int LOOKBACK = 128;

    /**
     * Whether a caret after {@code before} (the text just before it, at most {@link #LOOKBACK} characters) sits in a
     * tag's name: {@code <name|}, {@code </na|me}, or a fragment's {@code <|>} and {@code </|>}. The local check that
     * decides whether a resting caret is worth a {@code linkedEditingRange} request; the server decides the rest.
     */
    public static boolean inTagName(CharSequence before) {
        int i = before.length() - 1;
        while (i >= 0 && isNameChar(before.charAt(i))) {
            i--;
        }
        if (i >= 0 && before.charAt(i) == '/') {
            i--;
        }
        return i >= 0 && before.charAt(i) == '<';
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == ':' || c == '-' || c == '.' || c == '_' || c == '$';
    }

    /** The server's word pattern, or {@link #DEFAULT_WORD} when it sent none or one Java cannot compile. */
    public static Pattern wordPattern(@Nullable String javaScriptPattern) {
        if (javaScriptPattern == null || javaScriptPattern.isEmpty()) {
            return DEFAULT_WORD_PATTERN;
        }
        try {
            return Pattern.compile(javaScriptPattern);
        } catch (PatternSyntaxException e) {
            return DEFAULT_WORD_PATTERN;
        }
    }

    /**
     * The server's ranges, sorted, when they can be linked: at least two, none longer than {@link #MAX_RANGE}, none
     * overlapping, one of them holding {@code caret} (its ends included), and all with the same text (a stale
     * answer computed against other text fails this). Null otherwise.
     *
     * @param text the document's text over a range, read only for ranges that passed the cheap checks
     */
    public static @Nullable List<Range> validate(
            List<Range> ranges, int caret, int documentLength, Function<Range, String> text) {
        if (ranges.size() < 2) {
            return null;
        }
        List<Range> sorted = new ArrayList<>(ranges);
        sorted.sort(Comparator.comparingInt(Range::start));
        boolean holdsCaret = false;
        int previousEnd = -1;
        for (Range r : sorted) {
            if (r.start() < 0 || r.end() < r.start() || r.end() > documentLength || r.length() > MAX_RANGE) {
                return null;
            }
            if (r.start() < previousEnd || (r.start() == previousEnd && r.length() == 0)) {
                return null; // overlapping, or two ranges at one point: an edit there would belong to both
            }
            previousEnd = r.end();
            holdsCaret |= r.start() <= caret && caret <= r.end();
        }
        if (!holdsCaret) {
            return null;
        }
        String first = text.apply(sorted.getFirst());
        for (int i = 1; i < sorted.size(); i++) {
            if (!first.equals(text.apply(sorted.get(i)))) {
                return null;
            }
        }
        return List.copyOf(sorted);
    }

    /**
     * The index of the range an edit of {@code [position, position + removed)} lies wholly inside (its ends
     * included), or -1 when it touches text outside every range.
     */
    public static int editedRange(List<Range> ranges, int position, int removed) {
        for (int i = 0; i < ranges.size(); i++) {
            Range r = ranges.get(i);
            if (r.start() <= position && position + removed <= r.end()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * The ranges as an edit inside range {@code edited} left them, before any mirror: that range grows by the edit,
     * the ranges after it move with it.
     */
    public static List<Range> afterEdit(List<Range> ranges, int edited, int removed, int inserted) {
        int delta = inserted - removed;
        List<Range> out = new ArrayList<>(ranges.size());
        for (int i = 0; i < ranges.size(); i++) {
            Range r = ranges.get(i);
            if (i < edited) {
                out.add(r);
            } else if (i == edited) {
                out.add(new Range(r.start(), r.end() + delta));
            } else {
                out.add(new Range(r.start() + delta, r.end() + delta));
            }
        }
        return out;
    }

    /**
     * What to do once the user's edit left range {@code edited} holding {@code name}: the other ranges are set to it.
     * Null when a non-empty {@code name} no longer matches {@code word} in full, which ends the link. An empty name
     * always keeps it, as in VS Code: lemminx's pattern ({@code [^\s>]+}) would otherwise end the link on the Backspace
     * that clears the name, leaving the other tag one character long.
     *
     * @param ranges the ranges as {@link #afterEdit} left them
     */
    public static @Nullable Plan mirror(List<Range> ranges, int edited, String name, Pattern word) {
        if (!name.isEmpty() && !word.matcher(name).matches()) {
            return null;
        }
        List<Mirror> mirrors = new ArrayList<>();
        for (int i = ranges.size() - 1; i >= 0; i--) {
            Range r = ranges.get(i);
            if (i != edited) {
                mirrors.add(new Mirror(r.start(), r.end(), name));
            }
        }
        List<Range> after = new ArrayList<>(ranges.size());
        int shift = 0;
        int caretShift = 0;
        for (int i = 0; i < ranges.size(); i++) {
            Range r = ranges.get(i);
            int start = r.start() + shift;
            if (i == edited) {
                caretShift = shift;
                after.add(new Range(start, start + r.length()));
            } else {
                after.add(new Range(start, start + name.length()));
                shift += name.length() - r.length();
            }
        }
        return new Plan(List.copyOf(mirrors), List.copyOf(after), caretShift);
    }
}
