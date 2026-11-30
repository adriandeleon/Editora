package com.editora.vim;

/** The Vim options the engine reads, with Neovim's defaults ({@code hlsearch} and {@code incsearch} on). */
public final class VimOptions {

    public boolean ignoreCase;
    public boolean smartCase;
    public boolean hlsearch = true;
    public boolean incsearch = true;
    public boolean wrapscan = true;
    /** Milliseconds a mapping's start waits for the rest of a longer mapping ({@code timeoutlen}). */
    public int timeoutLen = 1000;
    /** vim-surround's {@code ys}, {@code cs}, {@code ds} and visual {@code S} (on, as in VSCodeVim). */
    public boolean surround = true;

    /**
     * vim-sneak's {@code s} / {@code S} two-character jumps ({@code z} / {@code Z} after an operator, {@code s} /
     * {@code Z} in visual mode), off as in IdeaVim: on, they take {@code s} and {@code S} from Vim's own commands.
     */
    public boolean sneak;

    /** vim-easymotion's {@code <leader><leader>} jumps, through Editora's AceJump (off, as in IdeaVim). */
    public boolean easymotion;
}
