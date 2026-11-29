package com.editora.vim;

/** The Vim options the engine reads, with Neovim's defaults ({@code hlsearch} and {@code incsearch} on). */
public final class VimOptions {

    public boolean ignoreCase;
    public boolean smartCase;
    public boolean hlsearch = true;
    public boolean incsearch = true;
    public boolean wrapscan = true;
}
