/**
 * Vim emulation: a pure engine (modes, the {@code [count]["x]operator motion} grammar, registers, marks, search, the
 * {@code :} command line) that drives an editor through {@link com.editora.vim.VimHost}. Nothing here touches JavaFX;
 * the editor side lives in {@code com.editora.ui.VimLayer}. See {@code docs/subsystems/vim.md}.
 */
@NullMarked
package com.editora.vim;

import org.jspecify.annotations.NullMarked;
