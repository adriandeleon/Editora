package com.editora.vim;

import java.util.Locale;

/** The text transformations behind Vim's edits ({@code J}, {@code ~}, {@code >}, …), as pure string functions. */
final class VimEdits {

    private VimEdits() {}

    /** {@code g~}, {@code gu}, {@code gU}, {@code ~}: how a case operator changes text. */
    enum CaseOp {
        TOGGLE,
        LOWER,
        UPPER
    }

    static String changeCase(String text, CaseOp op) {
        return switch (op) {
            case LOWER -> text.toLowerCase(Locale.ROOT);
            case UPPER -> text.toUpperCase(Locale.ROOT);
            case TOGGLE -> {
                StringBuilder out = new StringBuilder(text.length());
                text.codePoints().forEach(cp -> {
                    int swapped = Character.isUpperCase(cp)
                            ? Character.toLowerCase(cp)
                            : Character.isLowerCase(cp) ? Character.toUpperCase(cp) : cp;
                    out.appendCodePoint(swapped);
                });
                yield out.toString();
            }
        };
    }

    /** The leading blanks of {@code line}. */
    static String indentOf(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
            i++;
        }
        return line.substring(0, i);
    }

    /**
     * {@code >} / {@code <} on one line: {@code levels} indents added (or removed, when negative). Blank lines are
     * left alone, as Vim leaves them. A removal takes a tab or up to {@code tabWidth} spaces per level.
     */
    static String shift(String line, int levels, String unit, int tabWidth) {
        if (line.isBlank()) {
            return line;
        }
        if (levels > 0) {
            return unit.repeat(levels) + line;
        }
        int at = 0;
        for (int n = 0; n < -levels && at < line.length(); n++) {
            if (line.charAt(at) == '\t') {
                at++;
                continue;
            }
            int spaces = 0;
            while (at < line.length() && line.charAt(at) == ' ' && spaces < tabWidth) {
                at++;
                spaces++;
            }
            if (spaces == 0) {
                break;
            }
        }
        return line.substring(at);
    }

    /**
     * {@code J} (with {@code spaces}) or {@code gJ}: joins {@code next} onto {@code line}. {@code J} drops the next
     * line's indentation and puts one space between, none when the line ends in a blank, the next line starts with
     * {@code )} or is empty. Returns the joined line and, after a {@code '\0'}, the column of the join.
     */
    static String[] join(String line, String next, boolean spaces) {
        if (!spaces) {
            return new String[] {line + next, String.valueOf(line.length())};
        }
        String rest = next.stripLeading();
        String trimmedLine = line;
        boolean endsBlank = !line.isEmpty() && (line.endsWith(" ") || line.endsWith("\t"));
        if (rest.isEmpty()) {
            return new String[] {trimmedLine, String.valueOf(Math.max(trimmedLine.length() - 1, 0))};
        }
        if (endsBlank || rest.startsWith(")") || line.isEmpty()) {
            return new String[] {trimmedLine + rest, String.valueOf(trimmedLine.length())};
        }
        return new String[] {trimmedLine + " " + rest, String.valueOf(trimmedLine.length())};
    }

    /** Pads {@code line} with spaces to screen column {@code display}, for a block put or append past its end. */
    static String padTo(String line, int display, int tabWidth) {
        int width = Motions.displayCol(line, line.length(), tabWidth);
        return width >= display ? line : line + " ".repeat(display - width);
    }
}
