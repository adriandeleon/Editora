package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A vimrc as Vim mode reads it, and the mappings it defines at work. */
class VimConfigTest {

    private static VimEngineTest.Run load(String marked, String vimrc) {
        VimEngineTest.Run r = VimEngineTest.run(marked, "");
        List<String> skipped = VimConfig.load(r.engine(), r.host(), vimrc, "vimrc", 0);
        assertTrue(skipped.isEmpty(), "skipped: " + skipped);
        return r;
    }

    @Test
    void theLeaderIsReadAndUsedByTheMappingsAfterIt() {
        VimEngineTest.Run r = load("|a b c", """
                " my vimrc
                let mapleader = "\\<Space>"
                nnoremap <leader>w dw
                """);
        VimEngineTest.type(r.engine(), r.host(), " w");
        assertEquals("|b c", r.host().marked());
    }

    @Test
    void anAmbiguousMappingWaitsThenRunsTheShorterOne() {
        VimEngineTest.Run r = load("|a b c", """
                nnoremap ,d dw
                nnoremap ,dd dd
                """);
        VimEngineTest.type(r.engine(), r.host(), ",d");
        assertEquals("|a b c", r.host().marked(), "still waiting for ,dd");
        assertEquals(",d", r.engine().pendingKeys(), "the waiting keys show");
        r.host().fireTimers();
        assertEquals("|b c", r.host().marked(), "timed out: ,d");
        assertEquals("", r.engine().pendingKeys());
    }

    @Test
    void aPrefixThatGoesNowhereIsTakenAsTyped() {
        VimEngineTest.Run r = load("|abc", "nnoremap ,d dd\n");
        VimEngineTest.type(r.engine(), r.host(), ",x");
        assertEquals("|bc", r.host().marked(), ", is a motion (repeat f backwards: nothing), then x deletes");
    }

    @Test
    void anActionRunsAnEditoraCommand() {
        VimEngineTest.Run r = load("|a", """
                nnoremap gcc <Action>(edit.toggleComment)
                nnoremap <Space>s <Cmd>w<CR>
                nmap <silent> ,f <Cmd>edit.format<CR>
                """);
        VimEngineTest.type(r.engine(), r.host(), "gcc ,f");
        VimEngineTest.type(r.engine(), r.host(), " s");
        assertEquals(List.of("edit.toggleComment", "edit.format", "file.save"), r.host().commands);
    }

    @Test
    void onlyEditorasBlocksAreReadAndPluginLinesPassQuietly() {
        VimEngineTest.Run r = VimEngineTest.run("|abc", "");
        List<String> skipped = VimConfig.load(r.engine(), r.host(), """
                set nocompatible
                syntax on
                filetype plugin indent on
                call plug#begin()
                Plug 'tpope/vim-surround'
                call plug#end()
                colorscheme gruvbox
                if has('nvim')
                  nnoremap x dd
                else
                  nnoremap x X
                endif
                if has('editora')
                  nnoremap Q dd
                endif
                function! Foo()
                  echo 1
                endfunction
                lua << EOF
                require('x').setup()
                EOF
                set relativenumber
                """, "vimrc", 0);
        assertEquals(List.of("1: set nocompatible", "16: function! Foo()", "22: set relativenumber"), skipped);
        VimEngineTest.type(r.engine(), r.host(), "lx");
        assertEquals("|bc", r.host().marked(), "the else branch: x is X");
        assertTrue(r.engine().mappings().any(VimMappings.MapMode.NORMAL));
    }

    @Test
    void sourceReadsAnotherFileAndSetReachesTheOptions() {
        VimEngineTest.Run r = VimEngineTest.run("|a", "");
        r.host().files.put("~/.vimrc", "set ignorecase\nset timeoutlen=300\nnnoremap ,x x\n");
        List<String> skipped = VimConfig.load(r.engine(), r.host(), "source ~/.vimrc\n", "vimrc", 0);
        assertTrue(skipped.isEmpty(), skipped.toString());
        assertTrue(r.engine().options().ignoreCase);
        assertEquals(300, r.engine().options().timeoutLen);
        VimEngineTest.type(r.engine(), r.host(), ",x");
        assertEquals("|", r.host().marked());
    }

    @Test
    void aFileThatSourcesItselfStops() {
        VimEngineTest.Run r = VimEngineTest.run("|a", "");
        r.host().files.put("loop", "source loop\n");
        List<String> skipped = VimConfig.load(r.engine(), r.host(), "source loop\n", "vimrc", 0);
        assertEquals(List.of("1: source loop"), skipped);
    }

    @Test
    void aMappingToItselfIsTheKeyAndMappingsThatFeedEachOtherStop() {
        VimEngineTest.Run r = load("|abc", "nmap x x\n");
        VimEngineTest.type(r.engine(), r.host(), "x");
        assertEquals("|bc", r.host().marked(), "a rhs that starts with its lhs: that key is not mapped again (Neovim)");
        VimEngineTest.Run loop = load("|abc", "nmap a bb\nnmap b aa\n");
        VimEngineTest.type(loop.engine(), loop.host(), "a");
        // Doubling at each level, unbounded it is 2^100 keys and never returns. The message is the witness that the
        // expansion bound stopped it (VimEngine.MAX_MAP_EXPANSIONS), so no clock is needed to tell.
        assertEquals("error.recursiveMapping", loop.host().lastMessage, "doubling at each level: stopped");
        assertEquals("|abc", loop.host().marked());
    }

    @Test
    void exprMappingsAndLetVariables() {
        VimEngineTest.Run r = load("|a\nb\nc", """
                let g:del = 'dd'
                let twice = 1 + 1
                nnoremap <expr> Q v:count ? g:del : 'x'
                nnoremap <expr> W twice . 'x'
                nnoremap <expr> E nosuch
                """);
        VimEngineTest.type(r.engine(), r.host(), "Q");
        assertEquals("|\nb\nc", r.host().marked(), "no count: x");
        VimEngineTest.type(r.engine(), r.host(), "j1Q");
        assertEquals("\n|c", r.host().marked(), "a count: dd");
        VimEngineTest.type(r.engine(), r.host(), "E");
        assertEquals("error.badExpression", r.host().lastMessage, "a bad expression says so");
        assertEquals("\n|c", r.host().marked(), "and does nothing");
    }

    @Test
    void commandLineMappingsAndTheBangForms() {
        VimEngineTest.Run r = load("|a a", """
                cnoremap <C-a> <Home>
                noremap! ;; X
                """);
        assertTrue(r.engine().mappings().any(VimMappings.MapMode.COMMAND_LINE));
        assertTrue(r.engine().mappings().any(VimMappings.MapMode.INSERT), "map! is insert mode too");
        VimEngineTest.type(r.engine(), r.host(), ":/a/;;/<C-a>s");
        assertEquals(":s/a/X/", r.engine().commandLine(), "the mappings ran on the command line");
        assertEquals(2, r.engine().commandLineCaret(), "Home, then s typed there: the caret after it");
        VimEngineTest.type(r.engine(), r.host(), "<CR>");
        assertEquals("|X a", r.host().marked());
        VimConfig.load(r.engine(), r.host(), "cmapclear\n", "vimrc", 0);
        assertFalse(r.engine().mappings().any(VimMappings.MapMode.COMMAND_LINE));
        assertTrue(r.engine().mappings().any(VimMappings.MapMode.INSERT), "cmapclear leaves insert mode's");
    }

    @Test
    void onlyTheFirstBranchTakenIsReadAndSkippedHeredocsAndLoopsStayShut() {
        VimEngineTest.Run r = VimEngineTest.run("|abc", "");
        List<String> skipped = VimConfig.load(r.engine(), r.host(), """
                if has('editora')
                  set ignorecase
                elseif has('nvim')
                  set noignorecase
                else
                  set noignorecase
                endif
                if has('nvim')
                lua << EOF
                if x then y() end
                EOF
                endif
                function! F()
                  for i in [1, 2]
                    echo i
                  endfor
                  set nosurround
                endfunction
                set timeoutlen=321 " a comment after the value
                let mapleader = "," " and after a string
                """, "vimrc", 0);
        assertTrue(r.engine().options().ignoreCase, "the if branch only: not else too");
        assertEquals(321, r.engine().options().timeoutLen, "read after the Lua heredoc in a skipped block");
        assertTrue(r.engine().options().surround, "a function's body stays unread past its endfor");
        assertEquals(",", r.engine().mappings().leader(), "a comment after a string is a comment");
        assertEquals(List.of("13: function! F()"), skipped);
    }

    @Test
    void vimStringsReadAsKeyNotation() {
        assertEquals("<Space>", VimConfig.vimString("\"\\<Space>\""));
        assertEquals(",", VimConfig.vimString("','"));
        assertEquals("\\", VimConfig.vimString("'\\'"));
        assertEquals("<Bslash>", VimConfig.vimString("\"\\\\\""));
        assertFalse(VimConfig.condition("has('nvim')"));
        assertTrue(VimConfig.condition("!has('nvim')"), "not Neovim: Editora");
        assertTrue(VimConfig.condition(" has('ide')"));
    }
}
