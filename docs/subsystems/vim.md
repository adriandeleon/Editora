# Vim mode

How Vim's modal editing is built. Back to [the docs index](../README.md). Users' side:
[Vim mode](../../user-docs/guide/vim.md). Why it is built this way: [ADR 0019](../decisions/0019-vim-mode.md).

## The pieces

- [`vim/`](../../src/main/java/com/editora/vim) — the engine, pure Java with no JavaFX (`@NullMarked`):
  - `VimEngine`: the modes, the parser of `["x][count]operator[count]motion`, operators, visual mode, insert
    sessions, `.` and `q` / `@`.
  - `Motions`, `TextObjects`, `Scan`: motions and text objects as functions from an offset. The word motions
    follow Vim's `fwd_word`, `end_word`, `bck_word` and `bckend_word` step for step.
  - `ExCommands`: the `:` command line, its ranges and commands.
  - `VimPattern`: Vim's regex syntax translated to Java's.
  - `VimRegisters`: the registers, shared by every window.
  - `VimCtrlKeys`: who gets each Control chord.
- [`VimHost`](../../src/main/java/com/editora/vim/VimHost.java) is all the engine knows of the editor. It can read
  and replace text by line and offset, move the caret and selection, open an undo span, and run a command id.
- [`ui/VimSupport`](../../src/main/java/com/editora/ui/VimSupport.java) is one window's layer. It translates keys,
  implements `VimHost` over a `CodeArea` and its `EditorBuffer`, draws the block caret, and fills the status bar's
  Vim segment.
- [`command/ModalKeys`](../../src/main/java/com/editora/command/ModalKeys.java) is the hook in `KeyDispatcher`: the
  layer is offered each key first (see [Command & keymap](command-system.md#a-modal-layer-vim-mode)).

## Keys

- **Characters, not key codes.** A printable key reaches the engine as its `KEY_TYPED` character, so `$`, `%`, `{`
  and `}` work on any layout, AltGr and dead keys included. The press itself is left alone; RichTextFX does nothing
  with a printable press.
- **Presses.** Escape, Enter, Backspace, Tab, Delete, the arrows, Home and End, and Page Up / Page Down (as
  `Ctrl-B` / `Ctrl-F`) are read as presses, and so is Control with a letter. A Control chord goes to Vim only when
  `VimCtrlKeys` gives it Vim for the mode group (normal and visual, or insert). The defaults are in `CHORDS`; the
  user's choices are in `Settings.vimCtrlKeys` (`"n:C-d" → "editora"`). Alt and Cmd chords are never Vim's.
- **Insert mode does nothing per key.** The editor types, with auto-indent, auto-close, snippets, completion and
  multiple carets. The engine only hears what was typed (`VimEngine.typed` / `typedKey`) so that `.`, `3i` and `q`
  can repeat it. When the engine replays (`.`, `@a`, `:normal`), it types the keys itself, without those assists.
  Escape is left to a completion list that holds it (`KeyDispatcher.OWNED_CHORDS`), so the first Escape closes the
  list and the second leaves insert mode.
- **Where it applies.** Only to the active buffer's text views (`getArea()` and the split's `getSplitView()`). The
  terminal, text fields, tool windows and Project Map cards keep their keys.

## Undo, carets, selection

- **One undo history.** Every change opens `EditorBuffer.beginUndoSpan()`: a normal command, an insert session from
  `i` to Escape, a `.` replay, a macro, an ex command. VSCodeVim's most-voted bugs come from keeping a second history
  beside the editor's; this design avoids that. The engine never nests spans (`openChange`).
- **Visual mode** is a real selection that includes the character under the cursor (`selection=inclusive`). A block
  is shown as one selection per line through `placeOccurrenceCarets`. A block's `I`, `A` and `c` put a caret on
  every line and let the editor's multi-caret typing do the rest. Escape runs `edit.collapseCarets` and the caret
  goes back to the block's corner.
- **The block caret** is the RichTextFX caret node given an inline style: stroke one column wide
  (`EditorBuffer.columnAdvance()`), moved half a column right, at 60 % opacity. It changes only when the mode or the
  area changes, never per keystroke.

## Macros: two kinds

- **Vim's `q` / `@`** records engine keys into a register and replays them inside the engine.
- **Editora's macro recorder** still works in Vim mode. A character Vim used is recorded as a text step, and a key
  Vim used as a key step. On replay those arrive as synthetic events, which `KeyDispatcher` otherwise ignores
  completely (`MacroCapture.SYNTHETIC`), so the layer is asked about them before that early return. Without that,
  a replayed `x` was typed into the document. A command Vim runs (`u` → `edit.undo`) is not recorded a second time,
  because the key step is recorded first and opens the recorder's consequence window.

## Testing

- **`VimEngineTest`**: the engine on a string (`FakeVimHost`). `FakeVimHost` types what insert mode leaves to the
  editor, as the editor would.
- **`VimNeovimCasesTest`**: 345 cases (text, keys) with the text, caret and mode Neovim 0.10 ended with.
  [`scripts/vim-cases/record.lua`](../../scripts/vim-cases/record.lua) records them, running each in a fresh
  `nvim --clean` with Vim's defaults where Neovim's differ (`startofline`, no `Y` mapping) and the tests' 4-space
  indentation. The answers are kept in `src/test/resources/com/editora/vim/neovim-cases.json`, so the test does not
  need Neovim. To add a case, add its `name`, `text` and `keys` to the file and run
  `nvim -l scripts/vim-cases/record.lua src/test/resources/com/editora/vim/neovim-cases.json`. A case Editora means
  to do differently gets `"differs"` (why) and `"editora"` (what it does).
- **`VimModeFxTest`**: real key events in a window. It covers the dispatcher hook, insert typing through the editor,
  the command line in the status bar, the block caret, a text field left alone, an Editora macro replayed as Vim
  keys, and a Control chord given to Editora.

## Not done

Mappings and a vimrc, a leader key, surround, easymotion, `Ctrl-W` window commands, `=`, `:s///c`, `:registers`,
`:marks`, marks that follow edits, Vim in text fields and tool windows, and normal mode with several carets. The
evaluation that planned v1–v3 is kept outside the repository (`docs/vim-mode-evaluation.md` in the author's
checkout); the backlog is the list above and [TODO.md](../../TODO.md).
