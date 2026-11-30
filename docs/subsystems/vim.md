# Vim mode

How Vim's modal editing is built. Vim mode is **alpha**: the UI says so (the toggle command, the Settings card's
pill, the Welcome button, the guide). Back to [the docs index](../README.md). Users' side:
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

## Mappings and the vimrc

- **`VimMappings`** holds the mappings per mode (normal, visual, operator-pending, insert, command line),
  shared by every window. `<leader>` is replaced when a mapping is defined, as in Vim.
- **`VimEngine.mapped`** sits in front of the grammar. Keys that start a longer mapping wait in `mapPending` until
  the next key or `timeoutlen` (`VimHost.later`). When they can't become a mapping, the longest mapping that starts
  them runs and the rest are looked at again.
- **A budget per key.** One typed key may expand into at most `MAX_MAP_EXPANSIONS` mappings in all; past that
  (`nmap a bb` / `nmap b aa` doubles at each level) the whole expansion stops with "recursive mapping". As in Vim,
  a right-hand side that starts with its own left-hand side (`nmap n nzz`) does not map those keys again.
- **Where mappings apply.** Only at a command's start (after a count or a register) or for an operator's motion
  (`omap`), never to the second key of `gg` or to the character after `f` or `r`. `noremap` turns mapping off while
  its right-hand side is fed. A mapping that maps to itself stops at `MAX_MAP_DEPTH`.
- **Insert mappings.** Typing is the editor's, so `inoremap jk <Esc>` works when the last key arrives:
  `insertTyped` takes the `k` and removes the `j` already typed, after checking it is still there.
- **`<expr>` mappings** keep the expression as their one right-hand-side element. `VimEngine.expand` evaluates it
  with [`VimExpr`](../../src/main/java/com/editora/vim/VimExpr.java) against `exprEnv` (`v:count` from the pending
  count, options, `mode()`, `getline()` …) and feeds the value as keys. A `\<Key>` in a string is one private-use
  character, so `len()` and indexing count it as one key, as Vim's do. `:let g:x = expr` fills the variables it
  reads.
- **Command-line mappings** go through `mapped` like normal mode's, except while `Ctrl-R` waits for a register
  name. The command line keeps a caret as `cmdTail`, the count of characters after it, so text pre-filled at the
  end (`:'<,'>`, `:.,.+2`) needs nothing. `VimSupport` lets a Control chord through to the command line when a
  `cmap` starts with it, even one the command line doesn't own, and draws the caret as `▏` once it is off the end.
- **`VimConfig`** reads a vimrc line by line. It handles `set` (with errors held back by `VimEngine.quietly`),
  `let mapleader`, the map family, `source`, and `if has('editora')` blocks. Plugin and display lines are passed
  over quietly, and anything else is returned so the user is told once.
- **`VimSupport`** reads `<configDir>/vimrc` on attach when its modification time changed. It lists a mapping's
  continuations in `PrefixKeyHint` (`customPrefix`, its second source besides the keymap).

## Surround, windows, marks

- **Surround** is parsed ahead of the grammar (`parse` wraps `parseCore`):
  - `ys` + motion is parsed as `y` + motion, and the keys after it are the surrounding.
  - `ds` and `cs` read a target, and `cs` reads a surrounding after it.
  - Visual `S` reads a surrounding.
  - `surroundPair` gives the opening and closing text, and `changeSurround` finds the pair through the text
    objects.
- **`Ctrl-W`** commands go to `VimHost.window`, which maps them onto the split view and editor groups.
- **Marks** are `{line, col}`. `VimSupport` feeds every edit to `VimEngine.edited`, but only while there is a mark
  or a selection to reselect. Lines inserted or deleted above a mark move it, a split or joined line carries it, a
  deleted line takes it, and edits within a line leave its column alone. Neovim cases check this.
- **`:registers` and `:marks`** hand rows to `VimHost.pick` (a `QuickOpen` in the editor).

## `:s///c`

[`vim/SubstituteConfirm`](../../src/main/java/com/editora/vim/SubstituteConfirm.java) is one `:s` with the `c` flag
being asked about. While it is open, `VimEngine.key` gives it every key ahead of the mappings, as Vim's prompt reads
keys.

- It finds a match line by line, selects it, and `VimEngine.confirmPrompt()` puts the question on the status bar.
- Each replacement is its own undo step (`engine.change`), as Neovim shows (`yyyyyu` undoes only the last).
- The caret ends on the last line changed, or on the match asked about after `q`.
- `:g` sets `globalDepth`, and `:s///c` refuses to start under it: `:g` runs its command at each line inside one
  call.
- The Neovim cases `ex :s c …` pin the answers. Vim's own handling of an empty match at a line's end in confirm
  mode is left unpinned.

## Several carets

The engine has one caret. With several, `VimSupport` runs each normal-mode command at each of them (`atCarets`):

- **Gathering.** It gathers the command's keys until `VimEngine.classify` calls them whole. `classify` reads the
  grammar and the mappings only, and runs nothing.
- **Running.** It runs the keys at each caret from the last to the first, inside one undo span.
  - A `plainTextChanges` subscription moves the carets already done (`shiftCarets`), then the carets are placed
    again.
  - A command that starts insert mode keeps the insert session at the last caret only (`engine.reset` for the
    others). The editor types at all of them, and the span stays open until insert mode ends.
  - Escape steps every caret back one, but only when the insert began at several carets: visual block's `I` ends
    with one caret.
- **`Typed.ONCE`.** Commands that are about the window (visual mode, `:`, search, undo, `q`, `Ctrl-O`, `Ctrl-W`,
  `gt`, `gd`, `g&`, scrolling, `zz` …) collapse to the primary caret and run once. So does a mapping whose
  right-hand side is an Editora command or starts with `:`; any other mapping is classified by its right-hand side.
- **Once per line.** A linewise command (`VimEngine.linewise`: `dd`, `>>`, `gcc`, an operator with `j` / `k` /
  `G`) keeps one caret per line, so two carets on a line delete it once.

## Text fields

[`ui/VimTextFields`](../../src/main/java/com/editora/ui/VimTextFields.java) is Vim in Editora's own JavaFX text
controls. There is one for the app (`VimSupport.FIELDS`), with its own `VimEngine` over the shared registers,
options and mappings, so a field's mode never disturbs the editor's.

- **An editable `TextArea`** gets the modes through `FieldHost` / `FieldBuffer` (line starts found again only when
  the text changed). It starts in insert mode (`VimEngine.startInsert`) when it first has the keyboard. In normal
  mode with nothing pending, Escape and Tab are left to the dialog. The field's own undo serves `u`;
  `beginChange` is a no-op. The `:vim-normal` pseudo-class tints the text in normal and visual modes.
- **A one-line field** gets the command line's `Ctrl-W` / `Ctrl-U` / `Ctrl-H` / `Ctrl-R {reg}`
  ([`vim/VimLineEdits`](../../src/main/java/com/editora/vim/VimLineEdits.java), pure), each only while the
  insert-mode Control table gives it to Vim.
- **Routing.** In a main window the key dispatcher asks `VimSupport` first, and `VimSupport` passes a key that is
  not in the editor to `VimTextFields`. Dialogs and popups have no dispatcher, so `installOnWindows` adds key
  filters to every other window's scene. Every scene a `KeyDispatcher` is installed on (main windows, floating tool
  windows) is marked `KeyDispatcher.INSTALLED`, so it is never handled twice. With Vim mode off, the filters cost one boolean check per key.

## Tool windows

[`ui/VimToolWindows`](../../src/main/java/com/editora/ui/VimToolWindows.java), one per window, held by
`VimSupport`, gives a list, tree or table in a main window Vim's motions. It never moves anything itself.

- **Keys become keys.** `j` `k` `h` `l` `o` `Ctrl-D` `Ctrl-U` become Down, Up, Left, Right, Enter, Page Down and
  Page Up, sent to the control (`send`). So each tool window's own handling applies: Enter opens, a tree's Right
  expands. `gg` / `G` / `5G` select the row directly (no thousand Downs).
- **Counts and `g`** are kept per control, and the status bar shows them.
- **`/`** focuses the field `FilterFieldNav` registered on the list or tree (`FILTER_FIELD`).
- **What it leaves alone.** Every other key is the tool window's. `listOf` stops at text fields and styled text
  areas, so a console or an editor inside a tool window keeps its keys. Dialogs and popups have no dispatcher, so
  their lists are not reached.

## Sneak and easymotion

- **Sneak** is parsed ahead of the grammar (`parseSneak`), as surround is, while `VimOptions.sneak` is on. Its two
  characters go to `sneakText`, which `classify` saves and puts back. The command is the motion `sneak` /
  `sneakBack` with the prefix's register, count and operator (read by parsing the prefix with `l` in the motion's
  place). `;` and `,` repeat it while `sneakRepeats`, which an `f` or `t` clears.
- **easymotion** is mappings, `source` `"easymotion"`, from `<leader><leader>` keys to `nav.aceJumpWord`,
  `nav.aceJumpLine` and `nav.aceJump`. `setEasymotion` puts them in and takes them out. `VimConfig.load` makes them
  again at its end, with the leader the vimrc set. A `Plug` line naming vim-sneak, vim-easymotion or vim-surround
  turns the option on.
- **AceJump under Vim.** While the jump overlay is up it marks the area `editora.ownsKeys`, and `VimSupport` then
  stands aside, so its labels reach it.

## Not done

Sneak's label mode, easymotion after an operator, Vimscript beyond expressions (functions, lists), `=` in Python and plain text, per-caret registers, and in
text fields block selections, the search highlight and file commands. The evaluation that planned v1–v3 is kept
outside the repository (`docs/vim-mode-evaluation.md` in the author's checkout); the backlog is the list above and
[TODO.md](../../TODO.md).
