package com.editora.vim;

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
                    case '<', '>' -> out.append("\\b");
                    case 'a' -> out.append("[A-Za-z]");
                    case 'A' -> out.append("[^A-Za-z]");
                    case 'l' -> out.append("[a-z]");
                    case 'L' -> out.append("[^a-z]");
                    case 'u' -> out.append("[A-Z]");
                    case 'U' -> out.append("[^A-Z]");
                    case 'x' -> out.append("[0-9A-Fa-f]");
                    case 'X' -> out.append("[^0-9A-Fa-f]");
                    case 'h' -> out.append("[A-Za-z_]");
                    case 'H' -> out.append("[^A-Za-z_]");
                    case 's', 'S', 'd', 'D', 'w', 'W', 'n', 't', 'b' ->
                        out.append('\\').append(n);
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
            if (veryMagic) {
                switch (c) {
                    case '<', '>' -> out.append("\\b");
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
     * A {@code :s} replacement for {@link java.util.regex.Matcher#appendReplacement}: {@code &} and {@code \0} the
     * match, {@code \1}…{@code \9} groups, {@code \r} and {@code \n} a line break, {@code \&} a literal ampersand.
     */
    static String replacement(String vim) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < vim.length(); i++) {
            char c = vim.charAt(i);
            if (c == '\\' && i + 1 < vim.length()) {
                char n = vim.charAt(++i);
                if (n >= '0' && n <= '9') {
                    out.append('$').append(n);
                } else if (n == 'r' || n == 'n') {
                    out.append('\n');
                } else if (n == 't') {
                    out.append('\t');
                } else if (n == '\\' || n == '$') {
                    out.append('\\').append(n);
                } else {
                    out.append(n);
                }
            } else if (c == '&') {
                out.append("$0");
            } else if (c == '$') {
                out.append("\\$");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
