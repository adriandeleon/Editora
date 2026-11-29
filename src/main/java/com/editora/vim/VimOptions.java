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
}
