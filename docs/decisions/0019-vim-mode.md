# 0019 — Vim mode: a native engine in front of the keymap

**Status:** Accepted

## Context

Editora shipped five non-modal keymaps and no Vim. The guide said the flat chord-to-command resolver could not
express a modal state machine, and an HN-style review (2026-11-27) put "no Vim mode" first among a keyboard-first
editor's objections. The evaluation looked at how VS Code (VSCodeVim, vscode-neovim), JetBrains (IdeaVim), Zed and
Sublime Text (Vintage, NeoVintageous) do it:

- **VSCodeVim** runs its own engine in the extension host and keeps its own undo history. Its most-voted bugs
  (undo, latency) come from those two facts.
- **vscode-neovim** embeds real Neovim. It leaves insert-mode typing to the editor, and requires every user to
  install `nvim`.
- **IdeaVim** has its own engine, uses the IDE's undo, and settles Control-key conflicts per key and per mode
  (`sethandler`). It checks its tests against headless Neovim.
- **Zed** has a native engine too, and caches Neovim's answers so CI needs no `nvim`.
- **Sublime's Vintage** is a keymap-only vi mode, and its users moved to NeoVintageous's real state machine.

## Decision

- **A native Java engine** (`com.editora.vim`), pure and tested on strings. `VimHost` is its only view of the
  editor. Rejected:
  - Reusing IdeaVim's MIT `vim-engine`: about 80k lines of Kotlin with KSP and ANTLR, AWT `KeyStroke`, no published
    artifact and no stable API.
  - Embedding Neovim: every user installs it, and a second copy of each buffer would have to stay in sync with LSP,
    Local History, recovery and remote projects.
  - A `vim.json` keymap: a flat keymap has no modes.
- **A layer over the keymap, not a sixth keymap.** `KeyDispatcher` asks a `ModalKeys` layer first. Vim takes its
  keys, and the active keymap handles the rest. One setting (`vimMode`) turns it on over any keymap, so there is no
  `vim.mac.json` to keep in step (KBD-21).
- **Characters for printable keys** (`KEY_TYPED`) and presses for the rest, so Vim's punctuation commands work on
  every layout. The dispatcher's chords match key codes, which would not.
- **Insert mode is the editor's.** The engine is told what was typed and replays it only for `.`, counts and
  macros.
- **One undo history**: the editor's, through `beginUndoSpan`.
- **Control-key ownership is the user's**, per chord and per mode group, as with IdeaVim's `sethandler`. The defaults
  give Vim its everyday keys and leave Editora the palette, copy and the keys its keymaps lean on.
- **Neovim is the oracle**, cached: `scripts/vim-cases/record.lua` records each case's answer into a JSON file the
  tests read.

## Consequences

- Vim's behaviour lives in code Editora owns. Each difference a user reports becomes one more recorded case.
- The typing path gains one boolean check per key while Vim mode is off (`VimSupport.enabled`).
- Vim's own macros (`q`) and Editora's macros both work. Editora's needed the layer to see replayed (synthetic) key
  events.
- Not done yet: a vimrc and mappings, surround and easymotion, window commands, `=`, marks that follow edits, Vim in
  text fields, and normal mode with several carets. They build on the same engine and host.
