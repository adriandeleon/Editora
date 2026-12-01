package com.editora.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One colour literal a language server found ({@code textDocument/documentColor}): where it starts
 * (0-based line and column), the colour, each channel 0–1, and where the literal ends (exclusive), which the colour
 * picker rewrites. Kept free of lsp4j so the editor can draw it.
 */
public record ColorSwatch(
        int line, int column, double red, double green, double blue, double alpha, int endLine, int endColumn) {

    /** A swatch whose literal's end is not known: an empty range at its start. */
    public ColorSwatch(int line, int column, double red, double green, double blue, double alpha) {
        this(line, column, red, green, blue, alpha, line, column);
    }

    /** Whether the literal holds {@code line}:{@code column}, either end included (the caret just after it counts). */
    public boolean contains(int line, int column) {
        return !before(line, column, this.line, this.column) && !before(endLine, endColumn, line, column);
    }

    /** The same literal in another colour. */
    public ColorSwatch withColor(double red, double green, double blue, double alpha) {
        return new ColorSwatch(line, column, red, green, blue, alpha, endLine, endColumn);
    }

    /** {@code rrggbbaa} in lower-case hex — the colour as a CSS name and a style-class suffix. */
    public String hex() {
        return String.format(
                Locale.ROOT, "%02x%02x%02x%02x", channel(red), channel(green), channel(blue), channel(alpha));
    }

    private static int channel(double v) {
        return (int) Math.round(Math.max(0, Math.min(1, Double.isNaN(v) ? 0 : v)) * 255);
    }

    /**
     * {@code swatches} moved by one edit at {@code line}:{@code column} that replaced {@code removed} with {@code
     * inserted}, so they stay before their literals until the server's next answer: a
     * swatch after the edit moves with the text, one inside the replaced text is dropped, one before it stays. The
     * same list when none moves.
     */
    public static List<ColorSwatch> shifted(
            List<ColorSwatch> swatches, int line, int column, CharSequence removed, CharSequence inserted) {
        int removedBreaks = breaks(removed);
        int insertedBreaks = breaks(inserted);
        int oldEndLine = line + removedBreaks;
        int oldEndColumn = removedBreaks == 0 ? column + removed.length() : tail(removed);
        int newEndLine = line + insertedBreaks;
        int newEndColumn = insertedBreaks == 0 ? column + inserted.length() : tail(inserted);
        List<ColorSwatch> out = null;
        boolean noEdit = removed.isEmpty() && inserted.isEmpty();
        for (int i = 0; i < swatches.size(); i++) {
            ColorSwatch s = swatches.get(i);
            ColorSwatch moved;
            if (noEdit || before(s, line, column) && !before(line, column, s.endLine, s.endColumn)) {
                moved = s; // ends at or before the edit (no allocation: this runs on every keystroke)
            } else {
                int[] start;
                if (before(s, line, column)) {
                    start = new int[] {s.line, s.column};
                } else if (before(s, oldEndLine, oldEndColumn)) {
                    start = null; // its literal was replaced
                } else {
                    start = after(
                            s.line,
                            s.column,
                            oldEndLine,
                            oldEndColumn,
                            newEndLine,
                            newEndColumn,
                            insertedBreaks - removedBreaks);
                }
                if (start == null) {
                    moved = null;
                } else {
                    int[] end;
                    if (!before(line, column, s.endLine, s.endColumn)) {
                        end = new int[] {s.endLine, s.endColumn
                        }; // at or before the edit: an insertion there is not in it
                    } else if (before(s.endLine, s.endColumn, oldEndLine, oldEndColumn)) {
                        end = new int[] {newEndLine, newEndColumn}; // the edit ran inside the literal to its end
                    } else {
                        end = after(
                                s.endLine,
                                s.endColumn,
                                oldEndLine,
                                oldEndColumn,
                                newEndLine,
                                newEndColumn,
                                insertedBreaks - removedBreaks);
                    }
                    if (before(end[0], end[1], start[0], start[1])) {
                        end = start;
                    }
                    moved = s.at(start[0], start[1], end[0], end[1]);
                }
            }
            if (moved != s && out == null) {
                out = new ArrayList<>(swatches.subList(0, i));
            }
            if (out != null && moved != null) {
                out.add(moved);
            }
        }
        return out == null ? swatches : out;
    }

    /** A point at or after an edit's old end, moved with the text after the edit. */
    private static int[] after(
            int line, int column, int oldEndLine, int oldEndColumn, int newEndLine, int newEndColumn, int lineDelta) {
        return line == oldEndLine
                ? new int[] {newEndLine, newEndColumn + column - oldEndColumn}
                : new int[] {line + lineDelta, column};
    }

    private ColorSwatch at(int line, int column, int endLine, int endColumn) {
        return line == this.line && column == this.column && endLine == this.endLine && endColumn == this.endColumn
                ? this
                : new ColorSwatch(line, column, red, green, blue, alpha, endLine, endColumn);
    }

    private static boolean before(int line, int column, int atLine, int atColumn) {
        return line < atLine || (line == atLine && column < atColumn);
    }

    private static boolean before(ColorSwatch s, int line, int column) {
        return s.line() < line || (s.line() == line && s.column() < column);
    }

    private static int breaks(CharSequence text) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    /** The length of {@code text} after its last line break. */
    private static int tail(CharSequence text) {
        int i = text.length();
        while (i > 0 && text.charAt(i - 1) != '\n') {
            i--;
        }
        return text.length() - i;
    }
}
