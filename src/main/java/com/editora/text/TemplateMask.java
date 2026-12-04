package com.editora.text;

/**
 * An HTML Template as the HTML language server is shown it: every template tag blanked out, each character where it
 * was, so a position in the masked text is the same position in the template and nothing needs mapping back.
 *
 * <ul>
 *   <li>An expression that puts a value in the page, {@code {{ x }}}, {@code {{{ x }}}}, {@code <%= x %>} or
 *       {@code <%- x %>}, becomes underscores: a word where the value goes, so {@code var n = {{ n }};} in a
 *       {@code <script>} and {@code color: {{ c }};} in a {@code <style>} still parse, and {@code class="{{ c }}"}
 *       still is an attribute value.
 *   <li>A statement or comment, {@code {% if %}}, {@code {# note #}}, {@code <% if %>}, {@code <%# note %>} and a
 *       Mustache or Handlebars section ({@code {{#each}}}, {@code {{/each}}}, {@code {{^x}}}, {@code {{! note }}}),
 *       becomes spaces: it puts nothing in the page.
 * </ul>
 *
 * Line breaks stay, so lines and columns match. A tag with no end is left as it is (it is being typed). Pure.
 */
public final class TemplateMask {

    private TemplateMask() {}

    /** {@code text} with its template tags blanked out, the same length, line for line. */
    public static String mask(String text) {
        if (text.indexOf('{') < 0 && text.indexOf("<%") < 0) {
            return text;
        }
        char[] out = text.toCharArray();
        int n = text.length();
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            int end = -1;
            boolean value = false;
            if (c == '{' && i + 1 < n) {
                char d = text.charAt(i + 1);
                if (d == '{') {
                    boolean triple = i + 2 < n && text.charAt(i + 2) == '{';
                    end = closeOf(text, i + (triple ? 3 : 2), triple ? "}}}" : "}}");
                    char first = firstNonSpace(text, i + (triple ? 3 : 2), end);
                    value = triple || !(first == '#' || first == '/' || first == '^' || first == '!');
                } else if (d == '%') {
                    end = closeOf(text, i + 2, "%}");
                } else if (d == '#') {
                    end = closeOf(text, i + 2, "#}");
                }
            } else if (c == '<' && i + 1 < n && text.charAt(i + 1) == '%') {
                end = closeOf(text, i + 2, "%>");
                char first = i + 2 < n ? text.charAt(i + 2) : ' ';
                value = first == '=' || first == '-';
            }
            if (end < 0) {
                i++;
                continue;
            }
            char fill = value ? '_' : ' ';
            for (int k = i; k < end; k++) {
                char ch = text.charAt(k);
                if (ch != '\n' && ch != '\r') {
                    out[k] = fill;
                }
            }
            i = end;
        }
        return new String(out);
    }

    /** The index just past the first {@code close} at or after {@code from}, or -1 when there is none. */
    private static int closeOf(String text, int from, String close) {
        int at = text.indexOf(close, from);
        return at < 0 ? -1 : at + close.length();
    }

    /** The first character from {@code from} that is not a space, tilde or dash (Handlebars' {@code {{~#if}}}). */
    private static char firstNonSpace(String text, int from, int end) {
        int stop = end < 0 ? text.length() : end;
        for (int k = from; k < stop; k++) {
            char ch = text.charAt(k);
            if (!Character.isWhitespace(ch) && ch != '~' && ch != '-') {
                return ch;
            }
        }
        return ' ';
    }
}
