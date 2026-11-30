package com.editora.vim;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The Vimscript expressions an {@code <expr>} mapping reads, and the keys their values are. */
class VimExprTest {

    private static final VimExpr.Env ENV = new VimExpr.Env() {
        private final Map<String, Object> vars = Map.of("v:count", 3L, "g:name", "Vim");

        @Override
        public @Nullable Object variable(String name) {
            return vars.get(name);
        }

        @Override
        public @Nullable Object option(String name) {
            return name.equals("ignorecase") ? 0L : null;
        }

        @Override
        public @Nullable Object call(String name, List<Object> args) {
            return VimExpr.builtin(name, args);
        }
    };

    private static String keys(String expr) {
        return VimExpr.keys(expr, ENV);
    }

    @Test
    void precedenceAndConversionsAreVims() {
        assertEquals("7", keys("1 + 2 * 3"));
        assertEquals("2w", keys("(1 + 2) * 2 - 4 . 'w'"), ". binds as + and -, left to right");
        assertEquals("1", keys("'10' == 10"), "a number compares as a number");
        assertEquals("0", keys("'abc' ==# 'ABC'"));
        assertEquals("1", keys("'abc' ==? 'ABC'"));
        assertEquals("1", keys("'foo.java' =~ '\\.java$'"));
        assertEquals("0", keys("!1 || 0 && 1"));
        assertEquals("gj", keys("v:count == 0 ? 'j' : 'gj'"));
        assertEquals("Vim!", keys("g:name .. '!'"));
        assertEquals("Vim", keys("name"), "a bare name is g:");
    }

    @Test
    void indexingSlicingAndFunctions() {
        assertEquals("n", keys("'Nn'[1]"));
        assertEquals("", keys("'Nn'[5]"));
        assertEquals("bc", keys("'abcd'[1:2]"));
        assertEquals("cd", keys("'abcd'[-2:]"));
        assertEquals("ABC", keys("toupper('abc')"));
        assertEquals("3", keys("len('abc')"));
        assertEquals("1", keys("empty('')"));
        assertEquals("xxx", keys("repeat('x', 3)"));
    }

    @Test
    void keysInStringsAreOneKeyEachAndALiteralLessThanStaysLiteral() {
        assertEquals("iX<Esc>", keys("\"iX\\<Esc>\""));
        assertEquals("1", keys("len(\"\\<C-n>\")"), "\\<C-n> is one key");
        assertEquals("<C-n>", keys("\"\\<C-n>x\"[0]"));
        assertEquals("i<lt>", keys("'i<'"), "a < typed is a <, not the start of a key's name");
        assertEquals("<CR><Tab>", keys("\"\\r\\t\""));
        assertEquals("it's", keys("'it''s'"));
    }

    @Test
    void theBranchNotTakenIsNotLookedUpAndNumbersReadAsVimReadsThem() {
        assertEquals("0", keys("0 && nosuch"), "&& stops at a false left side");
        assertEquals("1", keys("1 || nosuch()"));
        assertEquals("y", keys("1 ? 'y' : &nosuch"));
        assertEquals("8", keys("010"), "octal");
        assertEquals("19", keys("019"), "not octal: decimal");
        assertEquals("5", keys("0b101"));
        assertEquals("", keys("'abc'[:-5]"), "an end before the start: nothing");
        assertEquals("abc", keys("'abc'[-5:]"), "a start before the first: from the first");
    }

    @Test
    void whatCannotBeReadSaysWhy() {
        assertThrows(VimExpr.ExprException.class, () -> keys("nosuch"));
        assertThrows(VimExpr.ExprException.class, () -> keys("nofn()"));
        assertThrows(VimExpr.ExprException.class, () -> keys("&nosuchoption"));
        assertThrows(VimExpr.ExprException.class, () -> keys("1 +"));
        assertThrows(VimExpr.ExprException.class, () -> keys("'open"));
        assertThrows(VimExpr.ExprException.class, () -> keys("1 2"));
        assertThrows(VimExpr.ExprException.class, () -> keys("0x"), "no digits: said, not a NumberFormatException");
        assertThrows(VimExpr.ExprException.class, () -> keys("99999999999999999999"));
    }
}
