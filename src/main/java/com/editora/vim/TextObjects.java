package com.editora.vim;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Vim's text objects ({@code iw}, {@code a(}, {@code it}, …) as pure functions from the caret to a {@link VimRange};
 * null when there is no such object around the caret.
 */
final class TextObjects {

    private TextObjects() {}

    /** Documents larger than this look for tags only in the lines around the caret. */
    static final int TAG_WINDOW_LINES = 4_000;

    /** {@code iw}, {@code aw}, {@code iW}, {@code aW}: on the caret's line, as Vim does for a count within a line. */
    static @Nullable VimRange word(VimBuffer b, int offset, int count, boolean big, boolean around) {
        int line = b.lineOf(offset);
        String text = b.line(line);
        int base = b.lineStart(line);
        if (text.isEmpty()) {
            // An empty line is an empty word: ciw types there, diw and yiw change nothing.
            return around ? null : VimRange.chars(base, base);
        }
        int col = Math.min(offset - base, text.length() - 1);
        int start = runStart(text, col, big);
        int end = col;
        boolean white = Scan.cls(text.charAt(col), big) == 0;
        if (!around) {
            for (int n = 0; n < count && end < text.length(); n++) {
                end = runEnd(text, end, big);
            }
            return VimRange.chars(base + start, base + end);
        }
        // aw: a word with the blanks after it (or, starting on blanks, the blanks and the word after them).
        end = col;
        for (int n = 0; n < count && end < text.length(); n++) {
            if (white || n > 0 && Scan.cls(text.charAt(end), big) == 0) {
                end = runEnd(text, end, big); // the blanks
                if (end < text.length()) {
                    end = runEnd(text, end, big); // the word
                }
            } else {
                end = runEnd(text, end, big); // the word
                if (end < text.length() && Scan.cls(text.charAt(end), big) == 0) {
                    end = runEnd(text, end, big); // its blanks
                }
            }
        }
        boolean trailingWhite = end > 0 && Scan.cls(text.charAt(end - 1), big) == 0;
        if (!white && !trailingWhite && start > 0 && Scan.cls(text.charAt(start - 1), big) == 0) {
            // No blanks after the word: take the ones before it, unless they are the line's indentation.
            int blankStart = runStart(text, start - 1, big);
            if (blankStart > 0) {
                start = blankStart;
            }
        }
        return VimRange.chars(base + start, base + end);
    }

    private static int runStart(String text, int col, boolean big) {
        int cls = Scan.cls(text.charAt(col), big);
        int at = col;
        while (at > 0 && Scan.cls(text.charAt(at - 1), big) == cls) {
            at--;
        }
        return at;
    }

    private static int runEnd(String text, int col, boolean big) {
        int cls = Scan.cls(text.charAt(col), big);
        int at = col;
        while (at < text.length() && Scan.cls(text.charAt(at), big) == cls) {
            at++;
        }
        return at;
    }

    /** {@code is} / {@code as}: the sentence around the caret, with ({@code as}) or without its trailing blanks. */
    static @Nullable VimRange sentence(VimBuffer b, int offset, int count, boolean around) {
        int start = offset == 0 ? 0 : Motions.sentence(b, Math.min(offset + 1, b.length()), 1, false);
        if (start == Motions.FAIL || start > offset) {
            start = 0;
        }
        int end = start;
        for (int n = 0; n < count; n++) {
            int next = Motions.sentence(b, end, 1, true);
            if (next == Motions.FAIL) {
                end = b.length();
                break;
            }
            end = next;
        }
        if (!around) {
            while (end > start && Scan.cls(b.charAt(end - 1), false) == 0) {
                end--;
            }
        }
        return VimRange.chars(start, end);
    }

    /** {@code ip} / {@code ap}: lines; a paragraph is a run of non-blank lines, a run of blank lines another. */
    static VimRange paragraph(VimBuffer b, int offset, int count, boolean around) {
        int line = b.lineOf(offset);
        int last = b.lineCount() - 1;
        int first = line;
        boolean blank = blank(b, line);
        while (first > 0 && blank(b, first - 1) == blank) {
            first--;
        }
        int end = line;
        int runs = around ? count * 2 : count;
        boolean kind = blank;
        for (int n = 0; n < runs; n++) {
            if (n > 0) {
                if (end >= last) {
                    break;
                }
                end++;
                kind = blank(b, end);
            }
            while (end < last && blank(b, end + 1) == kind) {
                end++;
            }
        }
        if (around && !blank && (end == last && !blank(b, end)) && first > 0) {
            // No blank lines after the paragraph: take the ones before it.
            while (first > 0 && blank(b, first - 1)) {
                first--;
            }
        }
        return VimRange.lines(first, end);
    }

    private static boolean blank(VimBuffer b, int line) {
        return b.line(line).isBlank();
    }

    /**
     * {@code i(}, {@code a{}, {@code i[}, {@code a<}: the {@code count}th pair of {@code open}/{@code close} around
     * the caret. An inner block whose brackets end and start lines of their own is the lines between them.
     */
    static @Nullable VimRange block(VimBuffer b, int offset, int count, char open, char close, boolean around) {
        int from = offset;
        int openAt = -1;
        for (int n = 0; n < count; n++) {
            openAt = enclosingOpen(b, from, open, close, n == 0);
            if (openAt < 0) {
                return null;
            }
            from = openAt - 1;
            if (from < 0 && n + 1 < count) {
                return null;
            }
        }
        int closeAt = Motions.matching(b, openAt, open, close, true);
        if (closeAt < 0) {
            return null;
        }
        if (around) {
            return VimRange.chars(openAt, closeAt + 1);
        }
        int start = openAt + 1;
        int end = closeAt;
        int openLine = b.lineOf(openAt);
        int closeLine = b.lineOf(closeAt);
        if (closeLine > openLine && start == b.lineEnd(openLine)) {
            boolean closeAlone = b.line(closeLine)
                    .substring(0, closeAt - b.lineStart(closeLine))
                    .isBlank();
            if (closeAlone) {
                if (closeLine - openLine < 2) {
                    return VimRange.chars(start, start); // nothing between the two lines
                }
                return VimRange.lines(openLine + 1, closeLine - 1);
            }
            start = b.lineStart(openLine + 1);
        }
        return VimRange.chars(start, end);
    }

    /** The {@code open} bracket enclosing {@code offset}; on a bracket of the pair, that one ({@code first} only). */
    private static int enclosingOpen(VimBuffer b, int offset, char open, char close, boolean first) {
        if (offset < 0) {
            return -1;
        }
        if (first && offset < b.length()) {
            char here = b.charAt(offset);
            if (here == open) {
                return offset;
            }
            if (here == close) {
                return Motions.matching(b, offset, close, open, false);
            }
        }
        Scan s = new Scan(b, offset);
        int depth = 0;
        int budget = Motions.MATCH_SCAN_LIMIT;
        while (budget-- > 0) {
            if (!s.atLineEnd()) {
                char c = s.ch();
                if (c == close) {
                    depth++;
                } else if (c == open) {
                    if (depth == 0) {
                        return s.offset();
                    }
                    depth--;
                }
            }
            if (s.dec() == -1) {
                return -1;
            }
        }
        return -1;
    }

    /** {@code i"}, {@code a'}, {@code i`}: the quoted text on the caret's line around (or after) the caret. */
    static @Nullable VimRange quote(VimBuffer b, int offset, char q, boolean around) {
        int line = b.lineOf(offset);
        String text = b.line(line);
        int base = b.lineStart(line);
        int col = offset - base;
        List<Integer> quotes = new ArrayList<>();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == q) {
                quotes.add(i);
            }
        }
        int open = -1;
        int close = -1;
        for (int i = 0; i + 1 < quotes.size(); i += 2) {
            int a = quotes.get(i);
            int z = quotes.get(i + 1);
            if (col >= a && col <= z) {
                open = a;
                close = z;
                break;
            }
            if (col < a && open < 0) {
                open = a; // the caret is before this pair: Vim takes the first quoted string after it
                close = z;
                break;
            }
        }
        if (open < 0) {
            return null;
        }
        if (!around) {
            return VimRange.chars(base + open + 1, base + close);
        }
        int start = open;
        int end = close + 1;
        if (end < text.length() && Scan.cls(text.charAt(end), false) == 0) {
            while (end < text.length() && Scan.cls(text.charAt(end), false) == 0) {
                end++;
            }
        } else {
            while (start > 0 && Scan.cls(text.charAt(start - 1), false) == 0) {
                start--;
            }
        }
        return VimRange.chars(base + start, base + end);
    }

    private static final Pattern TAG = Pattern.compile("<(/?)([A-Za-z][\\w:.-]*)(?:\"[^\"]*\"|'[^']*'|[^'\">])*?(/?)>");

    /** {@code it} / {@code at}: the {@code count}th element around the caret. */
    static @Nullable VimRange tag(VimBuffer b, int offset, int count, boolean around) {
        int line = b.lineOf(offset);
        int firstLine = b.length() > 2_000_000 ? Math.max(0, line - TAG_WINDOW_LINES) : 0;
        int lastLine =
                b.length() > 2_000_000 ? Math.min(b.lineCount() - 1, line + TAG_WINDOW_LINES) : b.lineCount() - 1;
        int base = b.lineStart(firstLine);
        String text = b.text(base, b.lineEnd(lastLine));
        int at = offset - base;
        record Element(int openStart, int openEnd, int closeStart, int closeEnd) {}
        Deque<int[]> stack = new ArrayDeque<>();
        Deque<String> names = new ArrayDeque<>();
        List<Element> around0 = new ArrayList<>();
        Matcher m = TAG.matcher(text);
        while (m.find()) {
            String name = m.group(2);
            if (!m.group(3).isEmpty()) {
                continue; // <br/>
            }
            if (m.group(1).isEmpty()) {
                stack.push(new int[] {m.start(), m.end()});
                names.push(name);
                continue;
            }
            // A closing tag: pop to its opening tag (skipping unclosed elements such as <p> or <li>).
            if (!names.contains(name)) {
                continue;
            }
            while (!names.isEmpty()) {
                int[] o = stack.pop();
                String n = names.pop();
                if (n.equals(name)) {
                    if (o[0] <= at && at < m.end()) {
                        around0.add(new Element(o[0], o[1], m.start(), m.end()));
                    }
                    break;
                }
            }
        }
        // Innermost first: the elements around the caret, sorted by size.
        around0.sort((x, y) -> Integer.compare(x.closeEnd() - x.openStart(), y.closeEnd() - y.openStart()));
        if (around0.size() < count) {
            return null;
        }
        Element e = around0.get(count - 1);
        return around
                ? VimRange.chars(base + e.openStart(), base + e.closeEnd())
                : VimRange.chars(base + e.openEnd(), base + e.closeStart());
    }
}
