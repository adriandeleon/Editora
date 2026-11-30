package com.editora.vim;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The part of Vimscript's expressions an {@code <expr>} mapping needs: numbers and strings, {@code ?:}, {@code ||},
 * {@code &&}, the comparisons ({@code == != > >= < <= =~ !~}, each with {@code #} and {@code ?}), {@code + - * / %},
 * {@code .} and {@code ..}, unary {@code ! - +}, indexing and slicing ({@code s[1]}, {@code s[1:2]}), parentheses,
 * {@code v:}/{@code g:} variables, {@code &option}s and function calls, which {@link Env} answers. A value is a
 * {@link Long} or a {@link String}, converted into each other as Vim converts them.
 *
 * <p>A key written {@code "\<C-n>"} in a string is one character of it here (from Unicode's private use area), as in
 * Vim it is one key, so {@code len()} and indexing count it as one; {@link #keys} turns the result back into key
 * notation, a literal {@code <} into {@code <lt>}. Pure.
 */
public final class VimExpr {

    /** What an expression reads from where it runs. */
    public interface Env {
        /** {@code v:count}, {@code g:foo}, {@code foo} (as {@code g:foo}); null when there is no such variable. */
        @Nullable
        Object variable(String name);

        /** {@code &ignorecase}; null when there is no such option. */
        @Nullable
        Object option(String name);

        /** A function call; null when there is no such function. */
        @Nullable
        Object call(String name, List<Object> args);
    }

    /** The expression could not be read or run. */
    public static final class ExprException extends RuntimeException {
        ExprException(String message) {
            super(message);
        }
    }

    private static final char FIRST_KEY = '';
    private static final char LAST_KEY = '';

    private final String src;
    private final Env env;
    /** The keys written {@code \<…>} so far, by their private-use character. */
    private final List<String> keyNames;

    private int pos;
    /** Reading a branch that is not taken ({@code 0 && x}): names are not looked up, as Vim skips them. */
    private boolean skipping;

    private VimExpr(String src, Env env, List<String> keyNames) {
        this.src = src;
        this.env = env;
        this.keyNames = keyNames;
    }

    /** The value of {@code expression}; the key names its strings wrote go into {@code keyNames}. */
    static Object evaluate(String expression, Env env, List<String> keyNames) {
        VimExpr e = new VimExpr(expression, env, keyNames);
        Object v = e.ternary();
        e.skipBlanks();
        if (e.pos < e.src.length()) {
            throw new ExprException("trailing characters: " + e.src.substring(e.pos));
        }
        return v;
    }

    /** What an {@code <expr>} mapping's right-hand side gives: the value of {@code expression} as Vim key notation. */
    public static String keys(String expression, Env env) {
        List<String> names = new ArrayList<>();
        return notation(asString(evaluate(expression, env, names)), names);
    }

    /** {@code value} with its private-use keys spelled out and a literal {@code <} as {@code <lt>}. */
    static String notation(String value, List<String> names) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int k = c - FIRST_KEY;
            if (c >= FIRST_KEY && c <= LAST_KEY && k < names.size()) {
                out.append(names.get(k));
            } else if (c == '<') {
                out.append("<lt>");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // --- conversions ---------------------------------------------------------------------------------------------

    /** A value as Vim's number: a string's leading digits (0 when there are none). */
    static long asNumber(Object v) {
        if (v instanceof Long n) {
            return n;
        }
        String s = ((String) v).strip();
        int i = 0;
        if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) {
            i++;
        }
        int start = i;
        while (i < s.length() && Character.isDigit(s.charAt(i))) {
            i++;
        }
        if (i == start) {
            return 0;
        }
        try {
            return Long.parseLong(s.substring(0, i));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static String asString(Object v) {
        return v instanceof Long n ? Long.toString(n) : (String) v;
    }

    static boolean truthy(Object v) {
        return asNumber(v) != 0;
    }

    private static Long bool(boolean b) {
        return b ? 1L : 0L;
    }

    // --- the grammar, lowest precedence first -------------------------------------------------------------------

    private Object ternary() {
        Object cond = or();
        skipBlanks();
        if (peek('?')) {
            pos++;
            boolean yes = truthy(cond);
            Object a = yes ? ternary() : skipped(this::ternary);
            expect(':');
            Object b = yes ? skipped(this::ternary) : ternary();
            return yes ? a : b;
        }
        return cond;
    }

    /** {@code read} with names not looked up: the branch of a {@code ?:}, {@code &&} or {@code ||} not taken. */
    private Object skipped(java.util.function.Supplier<Object> read) {
        boolean was = skipping;
        skipping = true;
        try {
            return read.get();
        } finally {
            skipping = was;
        }
    }

    private Object or() {
        Object left = and();
        while (consume("||")) {
            boolean done = truthy(left);
            Object right = done ? skipped(this::and) : and(); // exists('g:x') || g:x: g:x is not looked up
            left = bool(done || truthy(right));
        }
        return left;
    }

    private Object and() {
        Object left = compare();
        while (consume("&&")) {
            boolean off = !truthy(left);
            Object right = off ? skipped(this::compare) : compare(); // exists('g:x') && g:x
            left = bool(!off && truthy(right));
        }
        return left;
    }

    private static final String[] COMPARISONS = {"==", "!=", ">=", "<=", "=~", "!~", ">", "<", "isnot", "is"};

    private Object compare() {
        Object left = additive();
        skipBlanks();
        for (String op : COMPARISONS) {
            if (src.startsWith(op, pos) && !(op.equals("is") && src.startsWith("isnot", pos))) {
                pos += op.length();
                Boolean ignoreCase = null; // the option decides
                if (peek('#')) {
                    pos++;
                    ignoreCase = false;
                } else if (peek('?')) {
                    pos++;
                    ignoreCase = true;
                }
                Object right = additive();
                return bool(compare(op, left, right, ignoreCase));
            }
        }
        return left;
    }

    private boolean compare(String op, Object left, Object right, @Nullable Boolean ignoreCaseFlag) {
        boolean ignoreCase =
                ignoreCaseFlag != null ? ignoreCaseFlag : env.option("ignorecase") instanceof Long ic && ic != 0;
        if (op.equals("=~") || op.equals("!~")) {
            Pattern p = VimPattern.compile(asString(right), ignoreCase, false, true);
            if (p == null) {
                throw new ExprException("bad pattern: " + asString(right));
            }
            return p.matcher(asString(left)).find() == op.equals("=~");
        }
        int c;
        if (left instanceof String a && right instanceof String b) {
            c = ignoreCase ? a.compareToIgnoreCase(b) : a.compareTo(b);
        } else {
            c = Long.compare(asNumber(left), asNumber(right));
        }
        return switch (op) {
            case "==", "is" -> c == 0;
            case "!=", "isnot" -> c != 0;
            case ">" -> c > 0;
            case ">=" -> c >= 0;
            case "<" -> c < 0;
            default -> c <= 0;
        };
    }

    private Object additive() {
        Object left = multiplicative();
        while (true) {
            skipBlanks();
            if (consume("..")) {
                left = asString(left) + asString(multiplicative());
            } else if (peek('.')) {
                pos++;
                left = asString(left) + asString(multiplicative());
            } else if (peek('+')) {
                pos++;
                left = asNumber(left) + asNumber(multiplicative());
            } else if (peek('-')) {
                pos++;
                left = asNumber(left) - asNumber(multiplicative());
            } else {
                return left;
            }
        }
    }

    private Object multiplicative() {
        Object left = unary();
        while (true) {
            skipBlanks();
            char c = pos < src.length() ? src.charAt(pos) : 0;
            if (c != '*' && c != '/' && c != '%') {
                return left;
            }
            pos++;
            long a = asNumber(left);
            long b = asNumber(unary());
            left = switch (c) {
                case '*' -> a * b;
                case '/' -> b == 0 ? 0L : a / b;
                default -> b == 0 ? 0L : a % b;
            };
        }
    }

    private Object unary() {
        skipBlanks();
        if (peek('!')) {
            pos++;
            return bool(!truthy(unary()));
        }
        if (peek('-')) {
            pos++;
            return -asNumber(unary());
        }
        if (peek('+')) {
            pos++;
            return asNumber(unary());
        }
        return postfix(primary());
    }

    /** {@code s[i]} and {@code s[a:b]}: characters of a string (Vim counts bytes; here a key is one). */
    private Object postfix(Object value) {
        while (peek('[')) {
            pos++;
            String s = asString(value);
            skipBlanks();
            Object from = peek(':') ? null : ternary();
            skipBlanks();
            if (peek(':')) {
                pos++;
                skipBlanks();
                Object to = peek(']') ? null : ternary();
                expect(']');
                int a = from == null ? 0 : index(asNumber(from), s.length());
                long end = to == null ? s.length() - 1 : asNumber(to);
                long b = end < 0 ? s.length() + end : end; // a negative end before the start: nothing, as in Vim
                value = b < a || a >= s.length() ? "" : s.substring(a, (int) Math.min(b + 1, s.length()));
            } else {
                expect(']');
                long i = asNumber(from == null ? 0L : from);
                value = i < 0 || i >= s.length() ? "" : String.valueOf(s.charAt((int) i));
            }
        }
        return value;
    }

    private static int index(long i, int length) {
        return (int) Math.max(0, i < 0 ? length + i : i);
    }

    private Object primary() {
        skipBlanks();
        if (pos >= src.length()) {
            throw new ExprException("expression ends too soon");
        }
        char c = src.charAt(pos);
        if (c == '(') {
            pos++;
            Object v = ternary();
            expect(')');
            return v;
        }
        if (c == '"') {
            return doubleQuoted();
        }
        if (c == '\'') {
            return singleQuoted();
        }
        if (Character.isDigit(c)) {
            return number();
        }
        if (c == '&') {
            pos++;
            String name = name();
            if (name.startsWith("l:") || name.startsWith("g:")) {
                name = name.substring(2);
            }
            Object v = skipping ? Long.valueOf(0) : env.option(name);
            if (v == null) {
                throw new ExprException("unknown option: &" + name);
            }
            return v;
        }
        if (Character.isLetter(c) || c == '_') {
            String name = name();
            skipBlanks();
            if (peek('(')) {
                pos++;
                List<Object> args = new ArrayList<>();
                skipBlanks();
                if (!peek(')')) {
                    do {
                        args.add(ternary());
                        skipBlanks();
                    } while (consume(","));
                }
                expect(')');
                Object v = skipping ? Long.valueOf(0) : env.call(name, args);
                if (v == null) {
                    throw new ExprException("unknown function: " + name + "()");
                }
                return v;
            }
            if (name.equals("v:true")) {
                return 1L;
            }
            if (name.equals("v:false")) {
                return 0L;
            }
            Object v = skipping ? Long.valueOf(0) : env.variable(name.contains(":") ? name : "g:" + name);
            if (v == null) {
                throw new ExprException("undefined variable: " + name);
            }
            return v;
        }
        throw new ExprException("unexpected " + c);
    }

    private String name() {
        int start = pos;
        while (pos < src.length()
                && (Character.isLetterOrDigit(src.charAt(pos))
                        || src.charAt(pos) == '_'
                        || src.charAt(pos) == ':'
                        || src.charAt(pos) == '#')) {
            pos++;
        }
        return src.substring(start, pos);
    }

    private Object number() {
        int start = pos;
        int radix = 10;
        int digits = pos;
        if (src.startsWith("0x", pos) || src.startsWith("0X", pos)) {
            radix = 16;
            digits = pos + 2;
        } else if (src.startsWith("0b", pos) || src.startsWith("0B", pos)) {
            radix = 2;
            digits = pos + 2;
        } else if (src.charAt(pos) == '0' && pos + 1 < src.length() && Character.isDigit(src.charAt(pos + 1))) {
            radix = 8; // 010 is 8, as in Vim
            digits = pos + 1;
        }
        pos = digits;
        while (pos < src.length() && Character.digit(src.charAt(pos), radix) >= 0) {
            pos++;
        }
        if (radix == 8 && pos < src.length() && Character.isDigit(src.charAt(pos))) {
            radix = 10; // 019: not octal after all, decimal
            digits = start;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
        }
        if (pos == digits) {
            throw new ExprException("a number without digits: " + src.substring(start, pos));
        }
        try {
            return Long.parseLong(src.substring(digits, pos), radix);
        } catch (NumberFormatException e) {
            throw new ExprException("number too large: " + src.substring(start, pos));
        }
    }

    private String singleQuoted() {
        pos++;
        StringBuilder out = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                throw new ExprException("unfinished string");
            }
            char c = src.charAt(pos++);
            if (c == '\'') {
                if (peek('\'')) {
                    pos++;
                    out.append('\'');
                    continue;
                }
                return out.toString();
            }
            out.append(c);
        }
    }

    private String doubleQuoted() {
        pos++;
        StringBuilder out = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                throw new ExprException("unfinished string");
            }
            char c = src.charAt(pos++);
            if (c == '"') {
                return out.toString();
            }
            if (c != '\\' || pos >= src.length()) {
                out.append(c);
                continue;
            }
            char e = src.charAt(pos++);
            switch (e) {
                case 'n' -> out.append(key("<NL>"));
                case 'r' -> out.append(key("<CR>"));
                case 't' -> out.append(key("<Tab>"));
                case 'e' -> out.append(key("<Esc>"));
                case '\\' -> out.append('\\');
                case '"' -> out.append('"');
                case '<' -> {
                    int close = src.indexOf('>', pos);
                    if (close < 0) {
                        out.append('<');
                    } else {
                        out.append(key("<" + src.substring(pos, close + 1)));
                        pos = close + 1;
                    }
                }
                default -> out.append(e);
            }
        }
    }

    /** One key as one private-use character of a string. */
    private char key(String notation) {
        int i = keyNames.indexOf(notation);
        if (i < 0) {
            keyNames.add(notation);
            i = keyNames.size() - 1;
        }
        return (char) (FIRST_KEY + i);
    }

    // --- the scanner ---------------------------------------------------------------------------------------------

    private void skipBlanks() {
        while (pos < src.length() && (src.charAt(pos) == ' ' || src.charAt(pos) == '\t')) {
            pos++;
        }
    }

    private boolean peek(char c) {
        skipBlanks();
        return pos < src.length() && src.charAt(pos) == c;
    }

    private boolean consume(String s) {
        skipBlanks();
        if (src.startsWith(s, pos)) {
            pos += s.length();
            return true;
        }
        return false;
    }

    private void expect(char c) {
        if (!peek(c)) {
            throw new ExprException("expected " + c);
        }
        pos++;
    }

    /** {@code toupper} and its kin, for the {@link Env} of a host to reuse. */
    static @Nullable Object builtin(String name, List<Object> args) {
        String a = args.isEmpty() ? "" : asString(args.getFirst());
        return switch (name) {
            case "len", "strlen", "strchars" -> (long) a.length();
            case "empty" -> {
                if (args.isEmpty()) {
                    yield 1L;
                }
                yield bool(args.getFirst() instanceof Long n ? n == 0 : a.isEmpty());
            }
            case "toupper" -> a.toUpperCase(Locale.ROOT);
            case "tolower" -> a.toLowerCase(Locale.ROOT);
            case "string" -> args.isEmpty() || args.getFirst() instanceof Long ? a : "'" + a.replace("'", "''") + "'";
            case "str2nr" -> asNumber(a);
            case "repeat" -> args.size() < 2 ? a : a.repeat((int) Math.clamp(asNumber(args.get(1)), 0, 10_000));
            case "fnameescape", "shellescape" -> a;
            case "trim" -> a.strip();
            case "abs" -> Math.abs(asNumber(args.isEmpty() ? 0L : args.getFirst()));
            case "max", "min" -> {
                long best = args.isEmpty() ? 0 : asNumber(args.getFirst());
                for (Object o : args) {
                    long n = asNumber(o);
                    best = name.equals("max") ? Math.max(best, n) : Math.min(best, n);
                }
                yield best;
            }
            default -> null;
        };
    }
}
