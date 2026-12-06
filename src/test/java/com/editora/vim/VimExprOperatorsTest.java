package com.editora.vim;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Vimscript's operators, literals, slices and built-in functions as an {@code <expr>} mapping or {@code :let} reads
 * them, with what Vim 9 gives for each.
 */
class VimExprOperatorsTest {

    private static VimExpr.Env env(long ignoreCase) {
        return new VimExpr.Env() {
            private final Map<String, Object> vars = Map.of("g:name", "Vim", "v:count", 2L);

            @Override
            public @Nullable Object variable(String name) {
                return vars.get(name);
            }

            @Override
            public @Nullable Object option(String name) {
                return name.equals("ignorecase") ? ignoreCase : null;
            }

            @Override
            public @Nullable Object call(String name, List<Object> args) {
                return VimExpr.builtin(name, args);
            }
        };
    }

    private static String eval(String expr) {
        return VimExpr.keys(expr, env(0));
    }

    @Test
    void comparisonsAndMatchesFollowIgnorecaseUnlessTold() {
        assertEquals("1", eval("3 != 4"));
        assertEquals("0", eval("3 > 4"));
        assertEquals("1", eval("4 >= 4"));
        assertEquals("1", eval("3 < 4"));
        assertEquals("0", eval("4 <= 3"));
        assertEquals("1", eval("'b' > 'a'"));
        assertEquals("0", eval("'abc' =~ 'B'"));
        assertEquals("1", VimExpr.keys("'abc' =~ 'B'", env(1)), "ignorecase on: the match ignores case");
        assertEquals("0", VimExpr.keys("'abc' =~# 'B'", env(1)), "# matches case whatever the option");
        assertEquals("1", eval("'abc' =~? 'B'"));
        assertEquals("1", eval("'abc' !~ 'x'"));
        assertEquals("1", VimExpr.keys("'abc' == 'ABC'", env(1)));
        assertEquals("0", VimExpr.keys("'abc' ==# 'ABC'", env(1)));
        assertThrows(VimExpr.ExprException.class, () -> eval("'abc' =~ '\\('"), "a bad pattern is an error");
    }

    @Test
    void arithmeticAndUnaryOperators() {
        assertEquals("3", eval("7 / 2"));
        assertEquals("1", eval("7 % 3"));
        assertEquals("-1", eval("-3 + +2"));
        assertEquals("1", eval("!0"));
        assertEquals("0", eval("!1"));
        assertEquals("0", eval("!'1'"));
        assertEquals("6", eval("v:count * 3"));
    }

    @Test
    void numberLiteralsInEveryBase() {
        assertEquals("16", eval("0x10"));
        assertEquals("16", eval("0X10"));
        assertEquals("5", eval("0b101"));
        assertEquals("5", eval("0B101"));
        assertEquals("15", eval("017"), "a leading zero is octal");
        assertEquals("10", eval("10"));
        assertEquals("12", eval("'12abc' + 0"), "a string as a number reads its leading digits");
        assertEquals("-3", eval("'-3' + 0"));
        assertEquals("0", eval("'abc' + 0"));
    }

    @Test
    void stringsSlicesAndIndexes() {
        assertEquals("ell", eval("'hello'[1:3]"));
        assertEquals("hel", eval("'hello'[:2]"));
        assertEquals("llo", eval("'hello'[2:]"));
        assertEquals("", eval("'hello'[3:1]"));
        assertEquals("e", eval("'hello'[1]"));
        assertEquals("", eval("'hello'[10]"));
        assertEquals("ab", eval("'a' . 'b'"));
        assertEquals("ab", eval("'a' .. 'b'"));
        assertEquals("it's", eval("'it''s'"));
        assertEquals("a<Tab>b", eval("\"a\\tb\""));
        assertEquals("<CR>", eval("\"\\r\""));
        assertEquals("<Esc>", eval("\"\\e\""));
        assertEquals("<NL>", eval("\"\\n\""));
        assertEquals("a\\b", eval("\"a\\\\b\""));
        assertEquals("a\"b", eval("\"a\\\"b\""));
        assertEquals("<C-w>", eval("\"\\<C-w>\""));
        assertEquals("<lt>x", eval("\"\\<x\""), "no closing >: a plain <, which key notation writes <lt>");
        assertThrows(VimExpr.ExprException.class, () -> eval("\"unfinished"));
        assertThrows(VimExpr.ExprException.class, () -> eval("'unfinished"));
    }

    @Test
    void logicShortCircuitsAndSkipsWhatItDoesNotRead() {
        assertEquals("0", eval("0 && no_such_var"), "the right side is not read");
        assertEquals("1", eval("1 || no_such_var"));
        assertEquals("1", eval("1 && 2"));
        assertEquals("0", eval("0 || 0"));
        assertEquals("a", eval("1 ? 'a' : no_such_var"));
        assertEquals("b", eval("0 ? no_such_var : 'b'"));
        assertThrows(VimExpr.ExprException.class, () -> eval("no_such_var"));
        assertThrows(VimExpr.ExprException.class, () -> eval("1 +"));
        assertThrows(VimExpr.ExprException.class, () -> eval("(1"));
        assertThrows(VimExpr.ExprException.class, () -> eval("1 2"), "trailing characters");
    }

    @Test
    void variablesAndSpecialValues() {
        assertEquals("Vim", eval("g:name"));
        assertEquals("Vim", eval("name"), "a bare name is a global");
        assertEquals("1", eval("v:true"));
        assertEquals("0", eval("v:false"));
        assertThrows(VimExpr.ExprException.class, () -> eval("l:name"));
    }

    @Test
    void builtinFunctions() {
        assertEquals("1", eval("empty('')"));
        assertEquals("1", eval("empty(0)"));
        assertEquals("0", eval("empty('a')"));
        assertEquals("0", eval("empty(3)"));
        assertEquals("1", eval("empty()"));
        assertEquals("5", eval("string(5)"));
        assertEquals("'a''b'", eval("string(\"a'b\")"));
        assertEquals("ababab", eval("repeat('ab', 3)"));
        assertEquals("ab", eval("repeat('ab')"));
        assertEquals("", eval("repeat('ab', -1)"));
        assertEquals("4", eval("abs(-4)"));
        assertEquals("0", eval("abs()"));
        assertEquals("5", eval("max(1, 5, 3)"));
        assertEquals("2", eval("min(4, 2, 9)"));
        assertEquals("0", eval("max()"));
        assertEquals("x", eval("trim('  x ')"));
        assertEquals("42", eval("str2nr('42')"));
        assertEquals("A", eval("toupper('a')"));
        assertEquals("a", eval("tolower('A')"));
        assertEquals("3", eval("len('abc')"));
        assertEquals("a b", eval("fnameescape('a b')"));
        assertThrows(VimExpr.ExprException.class, () -> eval("nosuch(1)"));
    }
}
