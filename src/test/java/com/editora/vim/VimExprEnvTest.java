package com.editora.vim;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What a Vimscript expression reads from the editor ({@code line()}, {@code col()}, {@code getline()},
 * {@code mode()}, {@code expand()}, {@code exists()}, options and {@code v:} variables), seen through an
 * {@code <expr>} mapping that types its value: {@code Q} inserts it at the start of the line.
 */
class VimExprEnvTest {

    /** Defines {@code Q} to insert the value of {@code expr}, types {@code keys} then {@code Q}, returns the text. */
    private static String value(String marked, String expr, String keys) {
        return value(marked, expr, keys, null);
    }

    private static String value(String marked, String expr, String keys, @Nullable String fileName) {
        FakeVimHost host = new FakeVimHost(marked);
        host.fileName = fileName;
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        host.buffer.onEdit(e -> engine.edited(e.position(), e.line(), e.col(), e.removed(), e.inserted()));
        VimConfig.load(engine, host, "nnoremap <expr> Q 'I' . (" + expr + ") . \"\\<Esc>\"\n", "test.vim", 0);
        VimEngineTest.type(engine, host, keys + "Q");
        String line = host.buffer.line(host.buffer.lineOf(host.caret()));
        return line;
    }

    @Test
    void linesAndColumns() {
        assertEquals("2b", value("a\n|b\nc", "line('.')", ""));
        assertEquals("3b", value("a\n|b\nc", "line('$')", ""));
        assertEquals("3abc", value("ab|c", "col('.')", ""));
        assertEquals("4abc", value("ab|c", "col('$')", ""));
        assertEquals("bb", value("a\n|b", "getline('.')", ""));
        assertEquals("ab", value("a\n|b", "getline(1)", ""));
        assertEquals("cb", value("a\n|b\nc", "getline('$')", ""));
        assertEquals("b", value("a\n|b", "getline(9)", ""), "no such line: empty");
    }

    @Test
    void modeRegisterCountAndSearchDirection() {
        assertEquals("na", value("|a", "mode()", ""));
        assertEquals("\"a", value("|a", "v:register", ""));
        assertEquals("0a", value("|a", "v:count", ""));
        assertEquals("1a", value("|a", "v:count1", ""));
        assertEquals("1a", value("|a\na", "v:searchforward", "/a<CR>gg"));
        assertEquals("0a", value("|a\na", "v:searchforward", "?a<CR>gg"));
    }

    @Test
    void optionsReadAsNumbers() {
        assertEquals("0a", value("|a", "&ignorecase", ""));
        assertEquals("1a", value("|a", "&ic", ":set ic<CR>"));
        assertEquals("1a", value("|a", "&smartcase", ":set scs<CR>"));
        assertEquals("1a", value("|a", "&hls", ":set hls<CR>"));
        assertEquals("0a", value("|a", "&is", ":set nois<CR>"));
        assertEquals("1a", value("|a", "&wrapscan", ""));
        assertEquals("1000a", value("|a", "&timeoutlen", ""));
        assertEquals("4a", value("|a", "&tabstop", ""));
    }

    @Test
    void existsAndHas() {
        assertEquals("1a", value("|a", "exists('&ic')", ""));
        assertEquals("0a", value("|a", "exists('&nosuch')", ""));
        assertEquals("0a", value("|a", "exists('g:x')", ""));
        assertEquals("1a", value("|a", "exists('g:x')", ":let g:x = 1<CR>"));
        assertEquals("1a", value("|a", "exists('x')", ":let g:x = 1<CR>"), "a bare name is a global");
        assertEquals("1a", value("|a", "has('editora')", ""));
        assertEquals("0a", value("|a", "has('nvim')", ""));
    }

    @Test
    void expandReadsTheWordAndTheFileName() {
        assertEquals("foofoo.bar", value("fo|o.bar", "expand('<cword>')", ""));
        assertEquals("foo.barfoo.bar", value("fo|o.bar", "expand('<cWORD>')", ""));
        assertEquals("dir/a.txtx", value("|x", "expand('%')", "", "dir/a.txt"));
        assertEquals("a.txtx", value("|x", "expand('%:t')", "", "dir/a.txt"));
        assertEquals("dirx", value("|x", "expand('%:h')", "", "dir/a.txt"));
        assertEquals("txtx", value("|x", "expand('%:e')", "", "dir/a.txt"));
        assertEquals("dir/ax", value("|x", "expand('%:r')", "", "dir/a.txt"));
        assertEquals("ax", value("|x", "expand('%:t:r')", "", "dir/a.txt"));
        assertEquals("x", value("|x", "expand('%')", ""), "no file: empty");
        assertEquals(".x", value("|x", "expand('%:h')", "", "a.txt"), "no folder: .");
        assertEquals("x", value("|x", "expand('%:e')", "", "Makefile"), "no extension: empty");
    }
}
