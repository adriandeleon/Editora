package com.editora.vim;

/**
 * Vim's motions as pure functions from an offset to an offset. Word motions follow Vim's {@code fwd_word},
 * {@code end_word}, {@code bck_word} and {@code bckend_word} step for step. A result of -1 means the motion failed
 * (Vim beeps and nothing happens).
 */
final class Motions {

    private Motions() {}

    static final int FAIL = -1;

    /** Bound on the characters {@code %} looks through for a match, so a stray bracket in a huge file cannot hang. */
    static final int MATCH_SCAN_LIMIT = 5_000_000;

    // --- words ---------------------------------------------------------------------------------------------------

    /**
     * {@code w} / {@code W}. With {@code eol} (an operator is pending) the last word stops at the end of its line
     * instead of moving to the next line. Ends where the walk ended, possibly on a line end, which the caller clamps.
     */
    static int wordForward(VimBuffer b, int offset, int count, boolean big, boolean eol) {
        Scan s = new Scan(b, offset);
        for (int n = count - 1; n >= 0; n--) {
            int sclass = s.cls(big);
            boolean lastLine = s.line == b.lineCount() - 1;
            int i = s.inc();
            if (i == -1 || (i >= 1 && lastLine)) {
                return s.offset();
            }
            if (i >= 1 && eol && n == 0) {
                return s.offset();
            }
            if (sclass != 0) {
                while (s.cls(big) == sclass) {
                    i = s.inc();
                    if (i == -1 || (i >= 1 && eol && n == 0)) {
                        return s.offset();
                    }
                }
            }
            while (s.cls(big) == 0) {
                if (s.col == 0 && s.emptyLine()) {
                    break;
                }
                i = s.inc();
                if (i == -1 || (i >= 1 && eol && n == 0)) {
                    return s.offset();
                }
            }
        }
        return s.offset();
    }

    /**
     * {@code e} / {@code E} (inclusive). {@code stop} keeps a cursor already on a word's last character there for the
     * first count, which is what {@code cw} needs.
     */
    static int wordEnd(VimBuffer b, int offset, int count, boolean big, boolean stop) {
        Scan s = new Scan(b, offset);
        for (int n = count - 1; n >= 0; n--) {
            int sclass = s.cls(big);
            if (s.inc() == -1) {
                return FAIL;
            }
            if (s.cls(big) == sclass && sclass != 0) {
                if (skip(s, sclass, big, true)) {
                    return s.offset();
                }
            } else if (!stop || sclass == 0) {
                boolean finished = false;
                while (s.cls(big) == 0) {
                    if (s.col == 0 && s.emptyLine()) {
                        finished = true;
                        break;
                    }
                    if (s.inc() == -1) {
                        return s.offset();
                    }
                }
                if (finished) {
                    stop = false;
                    continue;
                }
                if (skip(s, s.cls(big), big, true)) {
                    return s.offset();
                }
            }
            s.dec();
            stop = false;
        }
        return s.offset();
    }

    /** {@code b} / {@code B}. */
    static int wordBackward(VimBuffer b, int offset, int count, boolean big) {
        Scan s = new Scan(b, offset);
        for (int n = count - 1; n >= 0; n--) {
            if (s.dec() == -1) {
                return n == count - 1 ? FAIL : s.offset();
            }
            boolean finished = false;
            while (s.cls(big) == 0) {
                if (s.col == 0 && s.emptyLine()) {
                    finished = true;
                    break;
                }
                if (s.dec() == -1) {
                    return s.offset();
                }
            }
            if (finished) {
                continue;
            }
            if (skip(s, s.cls(big), big, false)) {
                return s.offset();
            }
            s.inc();
        }
        return s.offset();
    }

    /** {@code ge} / {@code gE} (inclusive). */
    static int wordEndBackward(VimBuffer b, int offset, int count, boolean big) {
        Scan s = new Scan(b, offset);
        for (int n = count - 1; n >= 0; n--) {
            int sclass = s.cls(big);
            if (s.dec() == -1) {
                return n == count - 1 ? FAIL : s.offset();
            }
            if (sclass != 0) {
                while (s.cls(big) == sclass) {
                    if (s.dec() == -1) {
                        return s.offset();
                    }
                }
            }
            while (s.cls(big) == 0) {
                if (s.col == 0 && s.emptyLine()) {
                    break;
                }
                if (s.dec() == -1) {
                    return s.offset();
                }
            }
        }
        return s.offset();
    }

    /** Moves while the class stays {@code cls}; true when the walk hit the document's edge. */
    private static boolean skip(Scan s, int cls, boolean big, boolean forward) {
        while (s.cls(big) == cls) {
            if ((forward ? s.inc() : s.dec()) == -1) {
                return true;
            }
        }
        return false;
    }

    // --- within a line -------------------------------------------------------------------------------------------

    /** The offset of the first non-blank character of {@code line} (its end when it is all blank). */
    static int firstNonBlank(VimBuffer b, int line) {
        String text = b.line(line);
        int col = 0;
        while (col < text.length() && (text.charAt(col) == ' ' || text.charAt(col) == '\t')) {
            col++;
        }
        return b.lineStart(line) + col;
    }

    /** The offset of the last non-blank character of {@code line} ({@code g_}); the line start when blank. */
    static int lastNonBlank(VimBuffer b, int line) {
        String text = b.line(line);
        int col = text.length() - 1;
        while (col > 0 && (text.charAt(col) == ' ' || text.charAt(col) == '\t')) {
            col--;
        }
        return b.lineStart(line) + Math.max(col, 0);
    }

    /** The last character of {@code line}, or its start when it is empty: where normal mode's {@code $} rests. */
    static int lastChar(VimBuffer b, int line) {
        return b.lineStart(line) + Math.max(b.line(line).length() - 1, 0);
    }

    /**
     * {@code f}, {@code t}, {@code F}, {@code T}: the {@code count}th {@code c} on the line. {@code till} stops just
     * before it (after it, going back). {@code skipAdjacent} is the {@code ;} repeat of a {@code t}, which must not
     * stop again in front of the same character.
     */
    static int findChar(
            VimBuffer b, int offset, int count, int c, boolean forward, boolean till, boolean skipAdjacent) {
        int line = b.lineOf(offset);
        String text = b.line(line);
        int start = b.lineStart(line);
        int col = offset - start;
        int step = forward ? 1 : -1;
        int at = col;
        if (till && skipAdjacent && count == 1) {
            int next = col + step;
            if (next >= 0 && next < text.length() && text.codePointAt(next) == c) {
                at = next;
            }
        }
        for (int n = 0; n < count; n++) {
            at += step;
            while (at >= 0 && at < text.length() && text.codePointAt(at) != c) {
                at += step;
            }
            if (at < 0 || at >= text.length()) {
                return FAIL;
            }
        }
        if (till) {
            at -= step;
        }
        return start + at;
    }

    // --- display columns -----------------------------------------------------------------------------------------

    /** The screen column of {@code col} in {@code text}, with tabs {@code tabWidth} wide. */
    static int displayCol(String text, int col, int tabWidth) {
        int d = 0;
        for (int i = 0; i < col && i < text.length(); i++) {
            d = text.charAt(i) == '\t' ? (d / tabWidth + 1) * tabWidth : d + 1;
        }
        return d;
    }

    /** The character column that shows at screen column {@code display} (the character covering it). */
    static int colForDisplay(String text, int display, int tabWidth) {
        int d = 0;
        for (int i = 0; i < text.length(); i++) {
            int next = text.charAt(i) == '\t' ? (d / tabWidth + 1) * tabWidth : d + 1;
            if (next > display) {
                return i;
            }
            d = next;
        }
        return text.length();
    }

    // --- paragraphs and sentences --------------------------------------------------------------------------------

    /** {@code }} / {@code {}: the {@code count}th empty line after (before) the caret's line, or the document's edge. */
    static int paragraph(VimBuffer b, int offset, int count, boolean forward) {
        int line = b.lineOf(offset);
        int last = b.lineCount() - 1;
        for (int n = 0; n < count; n++) {
            // Leave the empty lines we are on, then walk to the next empty one.
            while (forward ? line < last : line > 0) {
                if (!b.line(line).isEmpty()) {
                    break;
                }
                line += forward ? 1 : -1;
            }
            while (forward ? line < last : line > 0) {
                line += forward ? 1 : -1;
                if (b.line(line).isEmpty()) {
                    break;
                }
            }
        }
        if (forward && line == last && !b.line(line).isEmpty()) {
            return b.length();
        }
        return b.lineStart(line);
    }

    /** {@code )} / {@code (}: the start of the {@code count}th sentence after (before) the caret. */
    static int sentence(VimBuffer b, int offset, int count, boolean forward) {
        int at = offset;
        for (int n = 0; n < count; n++) {
            int next = forward ? nextSentenceStart(b, at) : previousSentenceStart(b, at);
            if (next == FAIL) {
                return n == 0 ? FAIL : at;
            }
            at = next;
        }
        return at;
    }

    private static int nextSentenceStart(VimBuffer b, int offset) {
        Scan s = new Scan(b, offset);
        boolean startedEmpty = s.emptyLine();
        // An empty line ends a sentence; so does . ! ? followed by closing marks and a blank or a line end.
        while (true) {
            int i = s.inc();
            if (i == -1) {
                return offset == s.offset() ? FAIL : s.offset();
            }
            if (s.emptyLine() && s.col == 0) {
                if (!startedEmpty) {
                    return s.offset();
                }
                continue;
            }
            if (startedEmpty) {
                // The first non-blank after empty lines starts a sentence.
                if (s.cls(false) != 0) {
                    return s.offset();
                }
                continue;
            }
            char c = s.ch();
            if (c == '.' || c == '!' || c == '?') {
                Scan t = new Scan(b, s.offset());
                t.inc();
                while (")]\"'".indexOf(t.ch()) >= 0 && !t.atLineEnd()) {
                    t.inc();
                }
                if (t.ch() == ' ' || t.ch() == '\t' || t.atLineEnd()) {
                    while (t.cls(false) == 0) {
                        if (t.emptyLine() && t.col == 0) {
                            return t.offset();
                        }
                        if (t.inc() == -1) {
                            return t.offset();
                        }
                    }
                    return t.offset();
                }
            }
        }
    }

    private static int previousSentenceStart(VimBuffer b, int offset) {
        if (offset == 0) {
            return FAIL;
        }
        // Walk forward from a paragraph start (or the document's) and keep the last sentence start before the caret.
        int line = b.lineOf(offset);
        int from = line;
        while (from > 0 && !b.line(from - 1).isEmpty()) {
            from--;
        }
        if (from > 0 && b.lineStart(from) >= offset) {
            from--; // the caret is on a paragraph's first character: the previous start is in the paragraph above
            while (from > 0 && !b.line(from - 1).isEmpty()) {
                from--;
            }
        }
        int best = Motions.firstNonBlank(b, from);
        if (best >= offset) {
            best = b.lineStart(from);
            if (best >= offset) {
                return FAIL;
            }
        }
        int at = best;
        while (true) {
            int next = nextSentenceStart(b, at);
            if (next == FAIL || next >= offset) {
                return best;
            }
            best = next;
            at = next;
        }
    }

    // --- brackets ------------------------------------------------------------------------------------------------

    private static final String BRACKETS = "(){}[]";

    /**
     * {@code %}: the bracket matching the first bracket at or after the caret on its line (inclusive), or -1.
     * Handles {@code ( ) [ ] { }}; quotes and comments are not skipped, as in Vim without matchit.
     */
    static int matchPair(VimBuffer b, int offset) {
        int line = b.lineOf(offset);
        String text = b.line(line);
        int col = offset - b.lineStart(line);
        int at = col;
        while (at < text.length() && BRACKETS.indexOf(text.charAt(at)) < 0) {
            at++;
        }
        if (at >= text.length()) {
            return FAIL;
        }
        char open = text.charAt(at);
        int kind = BRACKETS.indexOf(open);
        boolean forward = kind % 2 == 0;
        char other = BRACKETS.charAt(forward ? kind + 1 : kind - 1);
        return matching(b, b.lineStart(line) + at, open, other, forward);
    }

    /** The offset of the bracket {@code other} balancing {@code open} at {@code offset}, or -1. */
    static int matching(VimBuffer b, int offset, char open, char other, boolean forward) {
        Scan s = new Scan(b, offset);
        int depth = 0;
        int budget = MATCH_SCAN_LIMIT;
        while (budget-- > 0) {
            char c = s.ch();
            if (!s.atLineEnd()) {
                if (c == open) {
                    depth++;
                } else if (c == other) {
                    depth--;
                    if (depth == 0) {
                        return s.offset();
                    }
                }
            }
            if ((forward ? s.inc() : s.dec()) == -1) {
                return FAIL;
            }
        }
        return FAIL;
    }
}
