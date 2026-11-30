package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.vim;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** vim-sneak's two-character jumps and vim-easymotion's mappings, as their documentation has them. */
class VimSneakTest {

    private static final String ON = ":set sneak<CR>";

    @Test
    void sJumpsToTheNextTwoCharactersAndSBack() {
        assertEquals("ab cd |ab ef", vim("|ab cd ab ef", ON + "sab"));
        assertEquals("|ab cd ab", vim("ab cd |ab", ON + "Sab"));
        assertEquals("x ab |ab ab", vim("|x ab ab ab", ON + "2sab"), "a count: the nth match");
        assertEquals("a\nxy\nz|ab", vim("|a\nxy\nzab", ON + "sab"), "over lines");
        assertEquals("|xy ab", vim("|xy ab", ON + "sqq"), "no match: the caret stays");
    }

    @Test
    void semicolonCommaAndEnterRepeatTheLastSneak() {
        assertEquals("ab ab |ab", vim("|ab ab ab", ON + "sab;"));
        assertEquals("ab |ab ab", vim("|ab ab ab", ON + "sab;,"));
        assertEquals("ab ab |ab", vim("|ab ab ab", ON + "sabs<CR>"), "s<CR>: the last sneak again");
        assertEquals("ab |xb xb", vim("|ab xb xb", ON + "sabfx;,"), "after an f, ; and , are f's again");
    }

    @Test
    void anOperatorTakesZAndVisualModeS() {
        assertEquals("|ab two", vim("|one ab two", ON + "dzab"), "exclusive, as vim-sneak's");
        assertEquals("|b", vim("|one ab", ON + "vsabd"), "visual: the caret lands on the match, which is selected");
        assertEquals("|\"one\" ab", vim("|one ab", ON + "ysiw\""), "surround still works");
    }

    @Test
    void offSIsVimsOwn() {
        assertEquals("|Xb", vim("|ab", "sX<Esc>"));
    }

    @Test
    void easymotionMapsTheLeaderTwiceToAceJump() {
        VimEngineTest.Run r = VimEngineTest.run("|one two", ":set easymotion<CR>");
        VimMappings m = r.engine().mappings();
        assertNotNull(m.get(VimMappings.MapMode.NORMAL, m.keys("<leader><leader>w")));
        VimEngineTest.type(r.engine(), r.host(), "\\\\w\\\\j\\\\f");
        assertEquals(List.of("nav.aceJumpWord", "nav.aceJumpLine", "nav.aceJump"), r.host().commands);
        VimEngineTest.type(r.engine(), r.host(), ":set noeasymotion<CR>");
        assertNull(m.get(VimMappings.MapMode.NORMAL, m.keys("<leader><leader>w")), "off: gone");
    }

    @Test
    void aPlugLineTurnsTheEmulationOnWithTheLeaderSetAfterIt() {
        VimEngineTest.Run r = VimEngineTest.run("|ab ab", "");
        List<String> skipped = VimConfig.load(r.engine(), r.host(), """
                call plug#begin()
                Plug 'easymotion/vim-easymotion'
                Plug 'justinmk/vim-sneak'
                call plug#end()
                let mapleader = ","
                """, "vimrc", 0);
        assertEquals(List.of(), skipped);
        VimMappings m = r.engine().mappings();
        assertNotNull(m.get(VimMappings.MapMode.NORMAL, m.keys(",,w")), "the leader the vimrc set");
        VimEngineTest.type(r.engine(), r.host(), "lsab");
        assertEquals("ab |ab", r.host().marked(), "sneak is on");
    }
}
