package com.editora.editops;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Re-indents lines as the editor's own typing would have indented them (Vim's {@code =}): each line gets the indent
 * Enter gives after the line above it ({@link Indenter#enterEdit}), and a line that starts with a closer ({@code }},
 * {@code end}, {@code fi}, {@code </div>}) is aligned to its opener, as typing it does. Blank lines are emptied, as
 * Vim's {@code =} empties them. Each line reads a bounded window of the text above it, so a whole large file costs
 * time in proportion to its size. Pure.
 */
public final class Reindent {

    /** How much of the text above a line its indent is worked out from (as Enter's own back-scan). */
    private static final int WINDOW = Indenter.MAX_SCAN * 2;

    /** How many lines below are read (whether a {@code /**} is closed yet). */
    private static final int BELOW = Indenter.MAX_STATEMENT_LINES;

    private Reindent() {}

    /**
     * Whether {@code language}'s indentation can be worked out from the lines above (brace, tag, keyword and Lisp
     * languages). Not Python, whose indentation is its meaning, nor plain text, whose indentation is the author's.
     */
    public static boolean supports(@Nullable String language) {
        if (language == null || "python".equals(language)) {
            return false;
        }
        return Indenter.styleFor(language) != Indenter.Style.PLAIN && Indenter.styleFor(language) != Indenter.Style.PY;
    }

    /**
     * The text of {@code lines} re-indented, joined by {@code \n}; {@code above} is the document before the first
     * of them (only its end is read), {@code after} the lines after the last (only their start is read).
     */
    public static String lines(
            String above, List<String> lines, List<String> after, String language, String unit, int tabSize) {
        int cut = Math.max(0, above.length() - WINDOW);
        if (cut > 0) {
            int nl = above.indexOf('\n', cut);
            cut = nl < 0 ? above.length() : nl + 1;
        }
        StringBuilder out = new StringBuilder(above.substring(cut));
        int start = out.length();
        Indenter.Style style = Indenter.styleFor(language);
        for (int i = 0; i < lines.size(); i++) {
            String body = lines.get(i).stripLeading();
            if (!body.isEmpty()) {
                out.append(indentFor(out, body, below(lines, after, i), language, unit, tabSize, style));
                out.append(body);
            }
            if (i < lines.size() - 1) {
                out.append('\n');
            }
        }
        return out.substring(start);
    }

    /** The lines after line {@code i}, for the look below (bounded). */
    private static String below(List<String> lines, List<String> after, int i) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int k = i + 1; k < lines.size() && n < BELOW; k++, n++) {
            sb.append('\n').append(lines.get(k));
        }
        for (int k = 0; k < after.size() && n < BELOW; k++, n++) {
            sb.append('\n').append(after.get(k));
        }
        return sb.toString();
    }

    private static String indentFor(
            StringBuilder out,
            String body,
            String below,
            String language,
            String unit,
            int tabSize,
            Indenter.Style style) {
        int from = Math.max(0, out.length() - WINDOW);
        if (from > 0) {
            int nl = out.indexOf("\n", from);
            from = nl < 0 ? out.length() : nl + 1;
        }
        String head = out.substring(from);
        int caret = lastNonBlankLineEnd(head);
        if (caret < 0) {
            return ""; // nothing above: the margin
        }
        String text = head + body + below;
        Indenter.EnterEdit enter = Indenter.enterEdit(text, caret, language, unit);
        String indent = Indenter.leadingWhitespace(firstLine(enter.insert().substring(1)));
        String line = head + indent;
        char first = body.charAt(0);
        if (Indenter.isCloserChar(style, first)) {
            // As the bracket is typed: the line holds its indent only, the caret where the bracket goes.
            return Indenter.closerAlignIndent(style, line + below, line.length(), tabSize, indent, first, unit);
        }
        if (style == Indenter.Style.XML && body.startsWith("</")) {
            return Indenter.closerAlignIndent(style, line + body + below, line.length() + 2, tabSize, indent);
        }
        if (style == Indenter.Style.BRACES) {
            String clause = body.startsWith(".") ? "." : caseLabel(body);
            if (clause != null && Indenter.completesCloserKeyword(style, indent + clause, language)) {
                String typed = line + clause;
                char last = clause.charAt(clause.length() - 1);
                return Indenter.closerAlignIndent(style, typed + below, typed.length(), tabSize, indent, last, unit);
            }
            return indent;
        }
        String word = firstWord(body);
        if (!word.isEmpty() && Indenter.completesCloserKeyword(style, indent + word + "\n", language)) {
            String typed = line + word;
            return Indenter.closerAlignIndent(style, typed + below, typed.length(), tabSize, indent, '\n', unit);
        }
        return indent;
    }

    /** {@code case 2:} / {@code default:} up to its colon, or null when the line is no label. */
    private static @Nullable String caseLabel(String body) {
        int colon = body.indexOf(':');
        return colon > 0 && (body.startsWith("case") || body.startsWith("default"))
                ? body.substring(0, colon + 1)
                : null;
    }

    /** The end of the last line of {@code head} that is not blank, or -1. */
    private static int lastNonBlankLineEnd(String head) {
        int end = head.endsWith("\n") ? head.length() - 1 : head.length();
        while (end > 0) {
            int start = head.lastIndexOf('\n', end - 1) + 1;
            if (!head.substring(start, end).isBlank()) {
                return end;
            }
            end = start - 1;
        }
        return -1;
    }

    private static String firstLine(String s) {
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }

    private static String firstWord(String body) {
        int i = 0;
        while (i < body.length() && (Character.isLetterOrDigit(body.charAt(i)) || body.charAt(i) == '_')) {
            i++;
        }
        return body.substring(0, i);
    }
}
