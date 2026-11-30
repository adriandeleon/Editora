package com.editora.vim;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.jspecify.annotations.Nullable;

/**
 * Translates a Vim search pattern (the default "magic" syntax, or very magic after {@code \v}) and a {@code :s}
 * replacement into Java's syntax. Covers what people type: {@code \( \) \| \+ \? \= \{n,m}}, {@code \< \>}, the
 * character classes (s, d, w, a, l, u, x after a backslash) and their capitals, {@code \c} / {@code \C}, {@code ~}-free literal
 * text, and {@code & \1 \r \n} in replacements. Pure.
 */
final class VimPattern {

    private VimPattern() {}

    /** A translated pattern and whether {@code \c} / {@code \C} settled the case. */
    record Translated(String regex, @Nullable Boolean ignoreCase) {}

    static Translated translate(String vim) {
        StringBuilder out = new StringBuilder();
        boolean veryMagic = false;
        Boolean ignoreCase = null;
        int i = 0;
        while (i < vim.length()) {
            char c = vim.charAt(i);
            if (c == '\\' && i + 1 < vim.length()) {
                char n = vim.charAt(i + 1);
                i += 2;
                switch (n) {
                    case 'v' -> veryMagic = true;
                    case 'm', 'M', 'V' -> veryMagic = false;
                    case 'c' -> ignoreCase = Boolean.TRUE;
                    case 'C' -> ignoreCase = Boolean.FALSE;
                    case '<' -> out.append(veryMagic ? "<" : WORD_START);
                    case '>' -> out.append(veryMagic ? ">" : WORD_END);
                    case '_' -> i = anyLine(vim, i, out); // \_s, \_. …: the class or a line break
                    case 'a' -> out.append("[A-Za-z]");
                    case 'A' -> out.append("[^A-Za-z\\n]");
                    case 'l' -> out.append("[a-z]");
                    case 'L' -> out.append("[^a-z\\n]");
                    case 'u' -> out.append("[A-Z]");
                    case 'U' -> out.append("[^A-Z\\n]");
                    case 'x' -> out.append("[0-9A-Fa-f]");
                    case 'X' -> out.append("[^0-9A-Fa-f\\n]");
                    case 'h' -> out.append("[A-Za-z_]");
                    case 'H' -> out.append("[^A-Za-z_\\n]");
                    // Vim's classes stop at a line's end (only \_ and \n cross it); Java's \s \S \D \W do not.
                    case 's' -> out.append("[ \\t]");
                    case 'S' -> out.append("[^ \\t\\n]");
                    case 'D' -> out.append("[^0-9\\n]");
                    case 'W' -> out.append("[^0-9A-Za-z_\\n]");
                    case 'd', 'w', 'n', 't', 'b' -> out.append('\\').append(n);
                    case 'e' -> out.append("\\e");
                    case '=' -> out.append(veryMagic ? "\\=" : "?");
                    case '{' -> {
                        if (veryMagic) {
                            out.append("\\{");
                        } else {
                            i = brace(vim, i, out);
                        }
                    }
                    default -> {
                        if ("()|+?{}".indexOf(n) >= 0) {
                            // Magic: \( is a group. Very magic: \( is a literal parenthesis.
                            out.append(veryMagic ? "\\" + n : String.valueOf(n));
                        } else if (Character.isDigit(n)) {
                            out.append('\\').append(n);
                        } else {
                            out.append(Pattern.quote(String.valueOf(n)));
                        }
                    }
                }
                continue;
            }
            i++;
            if (c == '[') {
                i = bracket(vim, i, out);
                continue;
            }
            if (c == '^' && !anchorBefore(vim, i - 1, veryMagic)) {
                out.append("\\^"); // x^2: a caret, not a line start
                continue;
            }
            if (c == '$' && !anchorAfter(vim, i, veryMagic)) {
                out.append("\\$"); // a$b: a dollar, not a line end
                continue;
            }
            if (veryMagic) {
                switch (c) {
                    case '<' -> out.append(WORD_START);
                    case '>' -> out.append(WORD_END);
                    case '=' -> out.append('?');
                    case '{' -> i = brace(vim, i, out);
                    case '@', '%', '&' -> out.append('\\').append(c);
                    default -> out.append(c);
                }
                continue;
            }
            switch (c) {
                // Literal in Vim's magic syntax, special in Java's.
                case '(', ')', '|', '+', '?', '{', '}' -> out.append('\\').append(c);
                case '~' -> out.append("~");
                default -> out.append(c);
            }
        }
        return new Translated(out.toString(), ignoreCase);
    }

    /** Vim's {@code \<} and {@code \>}: where a word starts and ends (Java's {@code \b} is either). */
    private static final String WORD_START = "(?<![\\w])(?=[\\w])";

    private static final String WORD_END = "(?<=[\\w])(?![\\w])";

    /** Whether the {@code ^} at {@code at} starts the pattern, a group or a branch (else it is a literal caret). */
    private static boolean anchorBefore(String vim, int at, boolean veryMagic) {
        if (at == 0) {
            return true;
        }
        String before = vim.substring(0, at);
        if (veryMagic) {
            return before.endsWith("(") || before.endsWith("|") || before.endsWith("%(");
        }
        return before.endsWith("\\(")
                || before.endsWith("\\|")
                || before.endsWith("\\%(")
                || before.endsWith("\\&")
                || before.matches("\\\\[cCvVmM]+"); // after a flag such as \c at the start
    }

    /** Whether the {@code $} just read (before {@code at}) ends the pattern, a group or a branch. */
    private static boolean anchorAfter(String vim, int at, boolean veryMagic) {
        String after = vim.substring(at);
        if (after.isEmpty()) {
            return true;
        }
        if (veryMagic) {
            return after.startsWith(")") || after.startsWith("|");
        }
        return after.startsWith("\\)")
                || after.startsWith("\\|")
                || after.startsWith("\\&")
                || after.matches("(\\\\[cC])+");
    }

    /** {@code \_x} whose {@code _} has been read: the class {@code x} (or any character for {@code .}) or a line break. */
    private static int anyLine(String vim, int i, StringBuilder out) {
        if (i >= vim.length()) {
            out.append("_");
            return i;
        }
        char k = vim.charAt(i);
        switch (k) {
            case '.' -> out.append("[\\s\\S]");
            case 's' -> out.append("[ \\t\\n]");
            case '^' -> out.append("^");
            case '$' -> out.append("$");
            default -> {
                if ("SdDwWaAlLuUxXhH".indexOf(k) >= 0) {
                    Translated one = translate("\\" + k);
                    out.append("(?:").append(one.regex()).append("|\\n)");
                } else {
                    out.append(Pattern.quote("_" + k));
                }
            }
        }
        return i + 1;
    }

    private static final java.util.Map<String, String> POSIX = java.util.Map.ofEntries(
            java.util.Map.entry("alpha", "\\p{Alpha}"),
            java.util.Map.entry("digit", "0-9"),
            java.util.Map.entry("alnum", "\\p{Alnum}"),
            java.util.Map.entry("lower", "\\p{Lower}"),
            java.util.Map.entry("upper", "\\p{Upper}"),
            java.util.Map.entry("space", " \\t\\r\\f\\x0B"),
            java.util.Map.entry("blank", " \\t"),
            java.util.Map.entry("punct", "\\p{Punct}"),
            java.util.Map.entry("xdigit", "0-9A-Fa-f"),
            java.util.Map.entry("cntrl", "\\p{Cntrl}"),
            java.util.Map.entry("print", "\\p{Print}"),
            java.util.Map.entry("graph", "\\p{Graph}"));

    /**
     * A {@code [...]} whose {@code [} has been read: Java's class for it, with {@code [:alpha:]} and the other POSIX
     * classes, Java's own specials ({@code [}, {@code &&}) escaped, and a negated class kept off line breaks, as
     * Vim's is. Returns the index after the {@code ]}; a {@code [} with no {@code ]} is a literal bracket.
     */
    private static int bracket(String vim, int i, StringBuilder out) {
        int j = i;
        boolean negate = j < vim.length() && vim.charAt(j) == '^';
        if (negate) {
            j++;
        }
        StringBuilder cls = new StringBuilder();
        boolean first = true;
        while (j < vim.length()) {
            char c = vim.charAt(j);
            if (c == ']' && !first) {
                out.append('[').append(negate ? "^\\n" : "").append(cls).append(']');
                return j + 1;
            }
            first = false;
            if (c == '[' && vim.startsWith("[:", j)) {
                int end = vim.indexOf(":]", j + 2);
                String name = end < 0 ? null : POSIX.get(vim.substring(j + 2, end));
                if (name != null) {
                    cls.append(name);
                    j = end + 2;
                    continue;
                }
            }
            if (c == '\\' && j + 1 < vim.length()) {
                char n = vim.charAt(j + 1);
                cls.append(n == 'n' ? "\\n" : n == 't' ? "\\t" : n == 'e' ? "\\e" : "\\" + n);
                j += 2;
                continue;
            }
            cls.append(c == '[' || c == '&' ? "\\" + c : String.valueOf(c)); // literal in Vim, special in Java
            j++;
        }
        out.append("\\["); // no closing bracket: Vim takes [ literally
        return i;
    }

    /**
     * A multi {@code \{n,m}} whose {@code {} has been read: its contents up to {@code }} (or {@code \}}) become Java's
     * {@code {n,m}}; {@code \{-n,m}} is the lazy form and {@code \{}} / {@code \{-}} are {@code *} / {@code *?}.
     * Returns the index after the closing brace.
     */
    private static int brace(String vim, int i, StringBuilder out) {
        int close = vim.indexOf('}', i);
        if (close < 0) {
            out.append("\\{");
            return i;
        }
        String body = vim.substring(i, close);
        if (body.endsWith("\\")) {
            body = body.substring(0, body.length() - 1);
        }
        boolean lazy = body.startsWith("-");
        if (lazy) {
            body = body.substring(1);
        }
        if (!body.matches("\\d*(,\\d*)?")) {
            out.append("\\{");
            return i;
        }
        if (body.isEmpty()) {
            out.append('*');
        } else if (body.startsWith(",")) {
            out.append("{0").append(body).append('}');
        } else {
            out.append('{').append(body).append('}');
        }
        if (lazy) {
            out.append('?');
        }
        return close + 1;
    }

    /**
     * The Java pattern for a Vim search: {@code ignorecase} unless {@code \C}; with {@code smartcase} an upper-case
     * letter in the pattern makes it case-sensitive. Null when it does not compile.
     */
    static @Nullable Pattern compile(String vim, boolean ignoreCase, boolean smartCase) {
        return compile(vim, ignoreCase, smartCase, true);
    }

    /**
     * As {@link #compile(String, boolean, boolean)}; {@code document} false is for matching one line at a time
     * ({@code :s}, {@code :g}): then {@code ^} and {@code $} are the line's ends even for an empty line, which
     * Java's MULTILINE {@code ^} never matches on its own.
     */
    static @Nullable Pattern compile(String vim, boolean ignoreCase, boolean smartCase, boolean document) {
        Translated t = translate(vim);
        boolean ignore = t.ignoreCase() != null ? t.ignoreCase() : ignoreCase && !(smartCase && hasUpper(vim));
        try {
            return Pattern.compile(
                    t.regex(),
                    (document ? Pattern.MULTILINE : 0)
                            | (ignore ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0));
        } catch (PatternSyntaxException e) {
            return null;
        }
    }

    private static boolean hasUpper(String vim) {
        for (int i = 0; i < vim.length(); i++) {
            char c = vim.charAt(i);
            if (c == '\\') {
                i++;
            } else if (Character.isUpperCase(c)) {
                return true;
            }
        }
        return false;
    }

    /**
     * What a {@code :s} replacement gives for one match, as Vim's {@code sub-replace-special}: {@code &} and
     * {@code \0} the match, {@code \1}–{@code \9} its groups (empty when there is no such group, as in Vim),
     * {@code \r} a line break, {@code \t} a tab, backslash-u and backslash-l the next character's case, {@code \U} /
     * {@code \L} until {@code \E} or {@code \e}, {@code \&} a literal {@code &}. The result is literal text (quote
     * it for {@link Matcher#appendReplacement}). Pure.
     */
    static String expand(String vim, Matcher m) {
        StringBuilder out = new StringBuilder();
        int[] one = {0}; // the next character: 1 upper, 2 lower
        int[] span = {0}; // until \E: 1 upper, 2 lower
        for (int i = 0; i < vim.length(); i++) {
            char c = vim.charAt(i);
            if (c == '&') {
                cased(out, m.group(), one, span);
                continue;
            }
            if (c != '\\' || i + 1 >= vim.length()) {
                cased(out, String.valueOf(c), one, span);
                continue;
            }
            char n = vim.charAt(++i);
            switch (n) {
                case 'u' -> one[0] = 1;
                case 'l' -> one[0] = 2;
                case 'U' -> span[0] = 1;
                case 'L' -> span[0] = 2;
                case 'E', 'e' -> span[0] = 0;
                case 'r', 'n' -> out.append('\n');
                case 't' -> cased(out, "\t", one, span);
                default -> {
                    if (n >= '0' && n <= '9') {
                        int g = n - '0';
                        String text = g <= m.groupCount() ? m.group(g) : null;
                        cased(out, text == null ? "" : text, one, span);
                    } else {
                        cased(out, String.valueOf(n), one, span); // \& \\ \/ \~ …: the character itself
                    }
                }
            }
        }
        return out.toString();
    }

    private static void cased(StringBuilder out, String text, int[] one, int[] span) {
        for (int k = 0; k < text.length(); ) {
            int cp = text.codePointAt(k);
            k += Character.charCount(cp);
            int mode = one[0] != 0 ? one[0] : span[0];
            one[0] = 0;
            out.appendCodePoint(mode == 1 ? Character.toUpperCase(cp) : mode == 2 ? Character.toLowerCase(cp) : cp);
        }
    }

    /** A replacement's {@code ~} (not {@code \~}) as {@code previous}, the last replacement, as Vim's {@code ~}. */
    static String withPrevious(String vim, @Nullable String previous) {
        if (previous == null || vim.indexOf('~') < 0) {
            return vim;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < vim.length(); i++) {
            char c = vim.charAt(i);
            if (c == '\\' && i + 1 < vim.length()) {
                out.append(c).append(vim.charAt(++i));
            } else if (c == '~') {
                out.append(previous);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
