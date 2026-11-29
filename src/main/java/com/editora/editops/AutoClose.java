package com.editora.editops;

import java.util.Locale;

/**
 * Pure decision logic for auto-closing brackets and quotes (no toolkit), so it is unit-tested.
 * {@link EditorBuffer} runs {@link #decide} on a typed character and performs the resulting edit.
 *
 * <ul>
 *   <li>Typing an opener {@code ( [ {} inserts the matching closer and keeps the caret between.</li>
 *   <li>Typing a quote {@code " ' `} inserts a pair, unless that would be awkward (next to a word
 *       char or another quote — e.g. an apostrophe in {@code don't}).</li>
 *   <li>Typing a closer/quote when the next char is exactly that char "types over" it (skip).</li>
 *   <li>Typing an opener/quote with a selection wraps the selection in the pair.</li>
 * </ul>
 */
public final class AutoClose {

    private AutoClose() {}

    public enum Action {
        NONE,
        INSERT_PAIR,
        /** The third quote of a Python triple quote: insert it and a closing triple quote, caret between. */
        INSERT_TRIPLE,
        SKIP_OVER,
        WRAP_SELECTION
    }

    /** What to do for a typed char, plus the closer to use (0 when not applicable). */
    public record Decision(Action action, char closer) {
        static final Decision NONE = new Decision(Action.NONE, (char) 0);
    }

    /** The closer for an opener/quote, or {@code 0} if {@code c} is not an opener or quote. */
    public static char closerFor(char c) {
        return switch (c) {
            case '(' -> ')';
            case '[' -> ']';
            case '{' -> '}';
            case '"' -> '"';
            case '\'' -> '\'';
            case '`' -> '`';
            default -> 0;
        };
    }

    public static boolean isOpener(char c) {
        return c == '(' || c == '[' || c == '{';
    }

    public static boolean isCloser(char c) {
        return c == ')' || c == ']' || c == '}';
    }

    public static boolean isQuote(char c) {
        return c == '"' || c == '\'' || c == '`';
    }

    /**
     * Decides the auto-close action. {@code prev}/{@code next} are the chars immediately before/after
     * the caret (0 if at a boundary); {@code hasSelection} is whether a non-empty selection exists.
     */
    public static Decision decide(char typed, char prev, char next, boolean hasSelection) {
        if (hasSelection && (isOpener(typed) || isQuote(typed))) {
            return new Decision(Action.WRAP_SELECTION, closerFor(typed));
        }
        if (!hasSelection && (isCloser(typed) || isQuote(typed)) && next == typed) {
            return new Decision(Action.SKIP_OVER, typed); // type over the existing closer/quote
        }
        if (isOpener(typed)) {
            // Only where a closer can sit: typing `(` to wrap `foo` gave `()foo`.
            return pairsBefore(next) ? new Decision(Action.INSERT_PAIR, closerFor(typed)) : Decision.NONE;
        }
        if (isQuote(typed) && shouldPairQuote(prev, next, typed)) {
            return new Decision(Action.INSERT_PAIR, typed);
        }
        return Decision.NONE; // plain closer or anything else: normal insertion
    }

    /**
     * As {@link #decide(char, char, char, boolean)}, knowing the line before the caret and the language. In
     * Python a quote after a string prefix ({@code f'}, {@code rb"}, {@code t'} …) pairs, the third quote of
     * a triple quote closes it as well (caret between), and a backtick (not Python syntax) does not pair. In
     * Clojure {@code '} and a backtick are the quote and syntax-quote reader macros, never string delimiters,
     * so they neither pair nor wrap a selection.
     */
    public static Decision decide(
            char typed, String lineBeforeCaret, char next, boolean hasSelection, String language, boolean inLiteral) {
        Decision d = decide(typed, lineBeforeCaret, next, hasSelection, language);
        // Inside a string, comment or regex a quote is text: `/['"]/` and `'He said "hi"'` must not grow pairs.
        // Brackets still pair there, as in VS Code.
        return inLiteral && isQuote(typed) && d.action() == Action.INSERT_PAIR ? Decision.NONE : d;
    }

    /** As {@link #decide(char, String, char, boolean, String, boolean)} outside any literal. */
    public static Decision decide(
            char typed, String lineBeforeCaret, char next, boolean hasSelection, String language) {
        Decision d = decideFor(typed, lineBeforeCaret, next, hasSelection, language);
        if (d.action() == Action.SKIP_OVER
                && (typed == '"' || typed == '\'')
                && !insideString(lineBeforeCaret, typed)) {
            // The quote after the caret opens a string, it does not close the one being typed: `foo(|"bar")` + `"`
            // stepped over it. Typed in, as VS Code does.
            return Decision.NONE;
        }
        return d;
    }

    /**
     * Whether the caret sits in a string of {@code quote}s on its line: an odd number of unescaped ones precede it,
     * a triple quote ({@code """}, Python's and Kotlin's) counting as one and the single quotes inside it as text.
     */
    static boolean insideString(String lineBeforeCaret, char quote) {
        boolean single = false;
        boolean triple = false;
        int n = lineBeforeCaret.length();
        for (int i = 0; i < n; i++) {
            char c = lineBeforeCaret.charAt(i);
            if (c == '\\') {
                i++; // the next character is escaped
            } else if (c == quote) {
                if (!single
                        && i + 2 < n
                        && lineBeforeCaret.charAt(i + 1) == quote
                        && lineBeforeCaret.charAt(i + 2) == quote) {
                    triple = !triple;
                    i += 2;
                } else if (!triple) {
                    single = !single;
                }
            }
        }
        return single || triple;
    }

    private static Decision decideFor(
            char typed, String lineBeforeCaret, char next, boolean hasSelection, String language) {
        char prev = lineBeforeCaret.isEmpty() ? 0 : lineBeforeCaret.charAt(lineBeforeCaret.length() - 1);
        if ("clojure".equals(language) && (typed == '\'' || typed == '`')) {
            return Decision.NONE;
        }
        if ("rust".equals(language) && typed == '\'' && !hasSelection) {
            // A lifetime (`<'a>`, `&'static`) far more often than a char literal: VS Code's Rust rules never pair it.
            return next == typed ? new Decision(Action.SKIP_OVER, typed) : Decision.NONE;
        }
        if ("dart".equals(language) && !hasSelection) {
            return dart(typed, lineBeforeCaret, prev, next);
        }
        if ("elixir".equals(language) && !hasSelection) {
            return elixir(typed, lineBeforeCaret, prev, next);
        }
        if (!"python".equals(language) || hasSelection) {
            return decide(typed, prev, next, hasSelection);
        }
        if (typed == '`') {
            return Decision.NONE;
        }
        if ((typed == '"' || typed == '\'') && next != typed) {
            if (opensTripleQuote(lineBeforeCaret, typed)) {
                return new Decision(Action.INSERT_TRIPLE, typed);
            }
            if (Character.isLetter(prev) && isStringPrefix(lineBeforeCaret) && !Character.isLetterOrDigit(next)) {
                return new Decision(Action.INSERT_PAIR, typed);
            }
        }
        return decide(typed, prev, next, hasSelection);
    }

    /**
     * Dart: no backtick strings, {@code '''} and {@code """} open multi-line strings, and {@code r} is the one
     * string prefix (a raw string).
     */
    private static Decision dart(char typed, String lineBeforeCaret, char prev, char next) {
        if (typed == '`') {
            return Decision.NONE;
        }
        if ((typed == '"' || typed == '\'') && next != typed) {
            if (opensTripleQuote(lineBeforeCaret, typed)) {
                return new Decision(Action.INSERT_TRIPLE, typed);
            }
            int n = lineBeforeCaret.length();
            boolean rawPrefix = prev == 'r'
                    && (n < 2
                            || !(Character.isLetterOrDigit(lineBeforeCaret.charAt(n - 2))
                                    || lineBeforeCaret.charAt(n - 2) == '_'));
            if (rawPrefix && !Character.isLetterOrDigit(next)) {
                return new Decision(Action.INSERT_PAIR, typed);
            }
        }
        return decide(typed, prev, next, false);
    }

    /**
     * Elixir: no backtick strings, {@code """} and {@code '''} open heredocs, {@code ?"} is a character literal
     * (never a string), and a sigil's letter ({@code ~s"}, {@code ~r'}) opens a string where a word would not.
     */
    private static Decision elixir(char typed, String lineBeforeCaret, char prev, char next) {
        if (typed == '`') {
            return Decision.NONE;
        }
        if ((typed == '"' || typed == '\'') && next != typed) {
            if (prev == '?') {
                return Decision.NONE;
            }
            if (opensTripleQuote(lineBeforeCaret, typed)) {
                return new Decision(Action.INSERT_TRIPLE, typed);
            }
            int n = lineBeforeCaret.length();
            boolean sigil = Character.isLetter(prev) && n >= 2 && lineBeforeCaret.charAt(n - 2) == '~';
            if (sigil && !Character.isLetterOrDigit(next)) {
                return new Decision(Action.INSERT_PAIR, typed);
            }
        }
        return decide(typed, prev, next, false);
    }

    /** Whether the line ends in two {@code q} that open an empty string (not the end of a longer quote run). */
    private static boolean opensTripleQuote(String before, char q) {
        int n = before.length();
        if (n < 2 || before.charAt(n - 1) != q || before.charAt(n - 2) != q) {
            return false;
        }
        if (n > 2 && before.charAt(n - 3) == q) {
            return false; // already a triple quote (or more)
        }
        // The two quotes must open a string here, not close one: an even number of q before them on the line.
        int count = 0;
        for (int i = 0; i < n - 2; i++) {
            if (before.charAt(i) == q && (i == 0 || before.charAt(i - 1) != '\\')) {
                count++;
            }
        }
        return count % 2 == 0;
    }

    /** Whether the word that ends the line is a Python string prefix ({@code r b u f t} and their pairs). */
    static boolean isStringPrefix(String before) {
        int end = before.length();
        int start = end;
        while (start > 0 && (Character.isLetterOrDigit(before.charAt(start - 1)) || before.charAt(start - 1) == '_')) {
            start--;
        }
        String word = before.substring(start, end).toLowerCase(Locale.ROOT);
        return switch (word) {
            case "r", "u", "b", "f", "t", "br", "rb", "fr", "rf", "tr", "rt" -> true;
            default -> false;
        };
    }

    /**
     * Whether an opening bracket typed before {@code next} gets its closer: at the end of the text or a line,
     * before whitespace, a closer, a separator or a quote ({@code ; : . , = } ] ) >}, and the closing quote of
     * the string being typed in) — VS Code's {@code autoCloseBefore}, plus quotes. Before a word or a number it
     * would close nothing the user means.
     */
    static boolean pairsBefore(char next) {
        return next == 0 || Character.isWhitespace(next) || ";:.,=}])>\"'`".indexOf(next) >= 0;
    }

    /** Whether typing a quote should auto-insert its pair (avoid contractions / mid-word / closings). */
    private static boolean shouldPairQuote(char prev, char next, char quote) {
        if (Character.isLetterOrDigit(prev) || prev == quote) {
            return false; // e.g. don't, identifier", or closing an existing string
        }
        if (isCloser(prev) || prev == '.') {
            return false; // "call(x)" / "Done." — a quote here ends a string, it does not start one
        }
        return !Character.isLetterOrDigit(next); // not right before a word
    }

    /** True when the caret sits inside a freshly auto-inserted empty pair, e.g. {@code (|)} or {@code "|"}. */
    public static boolean isEmptyPair(char prev, char next) {
        return (isOpener(prev) && next == closerFor(prev)) || (isQuote(prev) && next == prev);
    }
}
