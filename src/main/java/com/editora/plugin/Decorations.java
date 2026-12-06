package com.editora.plugin;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * What a {@link Decorator} draws on one file (plugin API level 2): text colours, background washes, problems,
 * inline notes and gutter marks. Plain values: no colours and no JavaFX, only positions and the theme's roles, so
 * every decoration looks right in every theme, light or dark.
 *
 * <p>Positions are 0-based: a line, and a column counted in UTF-16 units (a Java {@code String} index), as the
 * language server protocol counts them. A position past the end of its line or of the file is clamped to it; a
 * decoration wholly outside the file is left out.
 *
 * <p>Editora draws at most {@link #MAX_TOKENS} tokens, {@link #MAX_HIGHLIGHTS} highlights, {@link #MAX_PROBLEMS}
 * problems, {@link #MAX_NOTES} notes and {@link #MAX_GUTTER_MARKS} gutter marks of one decorator on one file; the
 * rest are left out and the Message Log says so once.
 *
 * @param tokens text coloured as a kind of code
 * @param highlights ranges washed behind the text
 * @param problems problems: underlined, marked on the scrollbar, listed in the Problems window, said on hover
 * @param notes text drawn inline that is not part of the file
 * @param gutter marks in the gutter beside a line
 */
public record Decorations(
        List<TokenStyle> tokens,
        List<Highlight> highlights,
        List<Problem> problems,
        List<InlineNote> notes,
        List<GutterMark> gutter) {

    /** The most tokens drawn per decorator and file. */
    public static final int MAX_TOKENS = 50_000;
    /** The most highlights drawn per decorator and file. */
    public static final int MAX_HIGHLIGHTS = 10_000;
    /** The most problems listed per decorator and file. */
    public static final int MAX_PROBLEMS = 5_000;
    /** The most inline notes drawn per decorator and file. */
    public static final int MAX_NOTES = 2_000;
    /** The most gutter marks drawn per decorator and file. */
    public static final int MAX_GUTTER_MARKS = 5_000;

    private static final Decorations NONE = new Decorations(List.of(), List.of(), List.of(), List.of(), List.of());

    /** Copies the lists; a null list is an empty one. */
    public Decorations {
        tokens = copy(tokens);
        highlights = copy(highlights);
        problems = copy(problems);
        notes = copy(notes);
        gutter = copy(gutter);
    }

    /** Nothing to draw. */
    public static Decorations none() {
        return NONE;
    }

    /** A builder to add decorations to one at a time. */
    public static Builder builder() {
        return new Builder();
    }

    /** Whether there is nothing to draw. */
    public boolean isEmpty() {
        return tokens.isEmpty() && highlights.isEmpty() && problems.isEmpty() && notes.isEmpty() && gutter.isEmpty();
    }

    private static <T> List<T> copy(@Nullable List<T> list) {
        return list == null ? List.of() : List.copyOf(list);
    }

    /**
     * A range of the text, {@code [start, end)}: from the start position up to, not including, the end position. It
     * may span lines.
     */
    public record Range(int startLine, int startCol, int endLine, int endCol) {

        /** Refuses a negative position and an end before the start. */
        public Range {
            if (startLine < 0 || startCol < 0 || endLine < 0 || endCol < 0) {
                throw new IllegalArgumentException(
                        "negative position in " + startLine + ":" + startCol + "-" + endLine + ":" + endCol);
            }
            if (endLine < startLine || (endLine == startLine && endCol < startCol)) {
                throw new IllegalArgumentException(
                        "end before start in " + startLine + ":" + startCol + "-" + endLine + ":" + endCol);
            }
        }

        /** Columns {@code [startCol, endCol)} of one line. */
        public static Range of(int line, int startCol, int endCol) {
            return new Range(line, startCol, line, endCol);
        }

        /** The whole of {@code line}: to the start of the next line. */
        public static Range line(int line) {
            return new Range(line, 0, line + 1, 0);
        }
    }

    /** A kind of code, coloured the way the theme colours it. */
    public enum TokenRole {
        KEYWORD,
        STRING,
        COMMENT,
        NUMBER,
        CONSTANT,
        TYPE,
        FUNCTION,
        VARIABLE,
        PARAMETER,
        PROPERTY,
        OPERATOR,
        TAG,
        ATTRIBUTE,
        ANNOTATION,
        ESCAPE,
        REGEXP,
        HEADING,
        /** Struck through and muted: something deprecated. */
        DEPRECATED
    }

    /**
     * A colour from the theme, for washes, notes and gutter marks: the accent, the status colours (warnings and
     * errors only for warnings and errors), or a muted one.
     */
    public enum Tint {
        ACCENT,
        INFO,
        SUCCESS,
        WARNING,
        ERROR,
        MUTED
    }

    /** How serious a {@link Problem} is: as a language server's diagnostics. */
    public enum Severity {
        ERROR,
        WARNING,
        INFO,
        HINT
    }

    /** The shape of a {@link GutterMark}, drawn in its tint at the gutter's size. */
    public enum GutterIcon {
        DOT,
        BAR,
        ARROW,
        CHECK,
        CROSS,
        FLAG,
        STAR,
        DIAMOND
    }

    /**
     * Text coloured as {@code role}. Where a language server colours the same characters, the server's colour wins;
     * over the grammar's, this one does. Drawn only in files Editora highlights with a grammar.
     */
    public record TokenStyle(Range range, TokenRole role, boolean bold, boolean italic) {

        /** Text coloured as {@code role}, in the theme's weight and slant for it. */
        public TokenStyle(Range range, TokenRole role) {
            this(range, role, false, false);
        }

        /** Refuses nulls. */
        public TokenStyle {
            java.util.Objects.requireNonNull(range, "range");
            java.util.Objects.requireNonNull(role, "role");
        }
    }

    /** A range washed in {@code tint} behind the text. */
    public record Highlight(Range range, Tint tint) {

        /** Refuses nulls. */
        public Highlight {
            java.util.Objects.requireNonNull(range, "range");
            java.util.Objects.requireNonNull(tint, "tint");
        }
    }

    /**
     * A problem, shown like a language server's: underlined in its severity's colour, marked on the scrollbar,
     * listed in the Problems window with the plugin's name as its source, and said when hovered.
     *
     * @param code the rule or error code, shown beside the message; null for none
     * @param url where the problem is explained, opened from the hover; null for none
     */
    public record Problem(
            Range range,
            Severity severity,
            String message,
            @Nullable String code,
            @Nullable String url) {

        /** A problem with no code and no link. */
        public Problem(Range range, Severity severity, String message) {
            this(range, severity, message, null, null);
        }

        /** Refuses nulls where a value is needed. */
        public Problem {
            java.util.Objects.requireNonNull(range, "range");
            java.util.Objects.requireNonNull(severity, "severity");
            java.util.Objects.requireNonNull(message, "message");
        }
    }

    /**
     * Text drawn inline on {@code line}, before the character at {@code col}, or after the line's last character
     * when {@code col} is {@link #END_OF_LINE}. It is not part of the file: it never moves the caret, enters a
     * selection or is copied.
     *
     * @param tooltip what hovering it says; null for nothing
     * @param key handed to {@link Decorator#clicked} when it is clicked; null: not clickable
     */
    public record InlineNote(
            int line,
            int col,
            String text,
            Tint tint,
            @Nullable String tooltip,
            @Nullable String key) {

        /** The column of a note drawn after its line's last character. */
        public static final int END_OF_LINE = -1;

        /** A note after the end of {@code line}. */
        public static InlineNote endOfLine(int line, String text, Tint tint) {
            return new InlineNote(line, END_OF_LINE, text, tint, null, null);
        }

        /** Refuses a negative line or column (but {@link #END_OF_LINE}), and nulls where a value is needed. */
        public InlineNote {
            java.util.Objects.requireNonNull(text, "text");
            java.util.Objects.requireNonNull(tint, "tint");
            if (line < 0 || col < END_OF_LINE) {
                throw new IllegalArgumentException("negative position " + line + ":" + col);
            }
        }
    }

    /**
     * A mark in the gutter beside {@code line}. One mark per line shows; of several on a line, the first wins.
     *
     * @param tooltip what hovering it says; null for nothing
     * @param key handed to {@link Decorator#clicked} when it is clicked; null: not clickable
     */
    public record GutterMark(
            int line,
            GutterIcon icon,
            Tint tint,
            @Nullable String tooltip,
            @Nullable String key) {

        /** Refuses a negative line, and nulls where a value is needed. */
        public GutterMark {
            java.util.Objects.requireNonNull(icon, "icon");
            java.util.Objects.requireNonNull(tint, "tint");
            if (line < 0) {
                throw new IllegalArgumentException("negative line " + line);
            }
        }
    }

    /** Collects decorations one at a time. Not thread-safe. */
    public static final class Builder {
        private final List<TokenStyle> tokens = new ArrayList<>();
        private final List<Highlight> highlights = new ArrayList<>();
        private final List<Problem> problems = new ArrayList<>();
        private final List<InlineNote> notes = new ArrayList<>();
        private final List<GutterMark> gutter = new ArrayList<>();

        private Builder() {}

        /** Colours {@code range} as {@code role}. */
        public Builder token(Range range, TokenRole role) {
            tokens.add(new TokenStyle(range, role));
            return this;
        }

        public Builder token(TokenStyle token) {
            tokens.add(token);
            return this;
        }

        /** Washes {@code range} in {@code tint}. */
        public Builder highlight(Range range, Tint tint) {
            highlights.add(new Highlight(range, tint));
            return this;
        }

        /** Reports a problem over {@code range}. */
        public Builder problem(Range range, Severity severity, String message) {
            problems.add(new Problem(range, severity, message));
            return this;
        }

        public Builder problem(Problem problem) {
            problems.add(problem);
            return this;
        }

        public Builder note(InlineNote note) {
            notes.add(note);
            return this;
        }

        public Builder gutter(GutterMark mark) {
            gutter.add(mark);
            return this;
        }

        /** The decorations added so far. */
        public Decorations build() {
            return new Decorations(tokens, highlights, problems, notes, gutter);
        }
    }
}
