---
title: Vim mode
description: Vim's modal editing over any keymap, with its motions, operators, registers, macros and command line.
category: Getting started
order: 3
---

Vim mode gives Editora Vim's modal editing: normal, insert and visual modes,
operators with motions and text objects, counts, registers, `.`, macros and the
`:` command line. It runs over the keymap you use, so everything Vim does not
take, such as the command palette, Find in Files and tool windows, keeps the
keymap's chords.

**Vim mode is alpha.** It is new: it is checked against Neovim, but it has
rough edges and gaps (listed at the end of this page). Please report what
breaks or behaves unlike Vim.

## Turning it on

- On the Welcome page's first-run card, choose **Vim**. That turns Vim mode on
  over the VS Code keymap.
- Or turn on **Settings → Keymaps → Vim → Vim mode**, over whichever keymap is
  selected above it.
- Or run **Keymap: Toggle Vim Mode (Alpha)** (`vim.toggleVimMode`) from the palette.

While it is on, the left end of the status bar shows the mode (`NORMAL`,
`INSERT`, `VISUAL`, …), the command you are halfway through typing, and
`recording @a` while `q` records. In normal mode the caret is a block over the
character it is on. Click the mode to open Vim's settings.

Vim mode works in the text of the active editor, in both halves of a split,
in Editora's own text fields (see [Text fields](#text-fields)), and in tool
windows' lists and trees (see [Tool windows](#tool-windows)). The terminal and
Project Map cards keep their own keys. A read-only
document can be moved around in but not changed.

## What it does

The engine is checked against Neovim: each case in its test suite was run
through Neovim 0.10, and Editora has to end with the same text, caret and mode.

- **Modes:** normal, insert, replace (`R`), visual by character (`v`), line
  (`V`) and block (`Ctrl+V`), and the command line. `Ctrl+O` in insert mode
  runs one normal-mode command.
- **Counts and registers:** `3dw`, `d3w`, `2"ayy`, the unnamed register, `a`–`z`
  (`A`–`Z` append), `0`–`9`, `-`, `_` (discard), and `+` / `*` for the system
  clipboard. `:set clipboard=unnamedplus` makes the clipboard the default.
- **Operators:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (comment,
  through Editora's Toggle Comment), `gq` (fill, through Fill Region), `=`
  (reindent, through Reindent Lines), and the doubled forms (`dd`, `yy`, `cc`,
  `>>`, `gcc`, `gUU`, `==`).
- **Motions:** `h j k l`, `w b e ge` and their WORD forms, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (and `50%`), `H M L`, `+ - _`,
  marks with `` ` `` and `'`, and searches with `/`, `?`, `n`, `N`, `*`, `#`.
- **Text objects:** `iw aw iW aW`, sentences `is as`, paragraphs `ip ap`,
  brackets `i( a( i[ a[ i{ a{ i< a<` (and `ib`, `iB`), quotes
  `` i" a" i' a' i` a` ``, and tags `it at`.
- **Edits:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` on numbers, `u` and `Ctrl+R`, and `.`.
- **Visual mode:** every operator, `o` to switch ends, `gv` to select again,
  `p` to replace the selection, `r`, `J`, `u` / `U` / `~`, `Ctrl+A` and
  `g Ctrl+A`, and, on a block, `I`, `A` (with `$`) and `c` typing on every line.
- **Macros:** `qa` … `q`, `@a`, `@@`, a count, `@:` for the last command line.
- **Scrolling and folds:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb`, and `zo zc za zR zM` on Editora's folds.
- **Into Editora:** `gd` goes to the definition, `gr` lists references, `K`
  shows the hover, `gR` renames, `[d` and `]d` move between problems, `gf` opens
  the file named under the caret, `gt` / `gT` switch tabs, and `Ctrl+O` /
  `Ctrl+I` go back and forward through the places you jumped from.

Undo is the editor's own: one insert session, or one normal-mode change, is
one undo step, and the document is clean again when you undo back to where you
saved. In insert mode the editor types as it always does, with auto-indent,
closing brackets, snippets and completion. Escape first closes a completion
list that is open, and leaves insert mode the second time.

## The command line

`:` opens it in the status bar. `Up` and `Down` (or `Ctrl+P` and `Ctrl+N`) go
through its history, `Tab` completes a command's name, and `Ctrl+R` followed by
a register inserts that register. `Left`, `Right`, `Home` and `End` (or
`Ctrl+B` and `Ctrl+E`) move the caret, which shows as a thin bar once it is off
the end; typing, `Backspace`, `Delete`, `Ctrl+W` and `Ctrl+U` work at it. A range comes first, as in Vim: `%`, `.`, `$`, line numbers, `'a`,
`'<,'>` for the visual selection, `/pattern/`, and offsets such as `.,+3`.

| Command | Does |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Save, save all, close the tab, quit (unsaved files are asked about, as in Editora) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Open a file, revert, a new file, split the editor |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Substitute, with the `g`, `c`, `i`, `I`, `n`, `e` and `&` flags |
| `:g/pat/cmd`, `:v/pat/cmd` | Run a command on every line that matches (or does not) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Line commands |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Sort lines |
| `:norm keys` | Run normal-mode keys on each line of the range |
| `:noh`, `:set` | Clear the search highlight; set an option |
| `:cmd edit.toggleComment` | Run any Editora command by its id |

Patterns use Vim's syntax, translated for Java: `\(…\)` groups, `\|`, `\+`,
`\=`, `\{n,m}`, `\<` and `\>`, `\v` for "very magic", `\c` and `\C`. In a
replacement, `&` is the match, `\1` a group, and `\r` a line break. A search
may carry an offset (`/foo/e`, `/foo/+1`).

With the `c` flag, `:s` asks about each match in turn. The match is selected,
and the status bar asks `replace with … (y/n/a/q/l/^E/^Y)?`: `y` replaces it,
`n` leaves it, `a` replaces it and all the rest, `l` replaces it and stops, and
`q` or `Esc` stops. `Ctrl+E` and `Ctrl+Y` scroll. Each replacement is its own
undo step, as in Vim. It cannot run inside `:g`.

`:set` knows `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` and `wrap` (the last two are
Editora's line numbers and word wrap).

`:registers` lists the registers that hold something; pick one to put it after
the caret. `:marks` lists the marks; pick one to jump to it. Marks keep their
line and column as Vim's do: lines added or deleted above a mark move it, and a
mark goes with its line when the line is deleted.

![Shelf.java in Vim mode with three lines selected in Visual Line mode and the command line in the status bar reading :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "A substitute over a Visual Line selection, typed on the command line.")

## Your vimrc

Vim mode reads `vimrc` in Editora's configuration folder (`~/.editora/vimrc`).
**Keymap: Edit Vim Mode's vimrc** (`vim.editVimrc`) opens it, and writes a
starting one with examples the first time. It is read when Vim mode starts and
again when you switch tabs after saving it; **Keymap: Reload Vim Mode's
vimrc** reads it at once, and so does `:source $MYVIMRC`.

```vim
let mapleader = "\<Space>"
nnoremap <leader>w :w<CR>
nnoremap <leader>p <Action>(palette.show)
nnoremap <leader>f <Cmd>nav.gotoFile<CR>
inoremap jk <Esc>
cnoremap <C-a> <Home>
set ignorecase smartcase
source ~/.vimrc
```

- **Mappings:** `map`, `noremap`, and their `n`, `v`, `x`, `o`, `i` and `c`
  (command line) forms, `map!` and `noremap!` (insert mode and the command
  line), `unmap` and `mapclear` in the same forms, `<leader>`, `<Nop>`, and
  `<silent>`, `<buffer>` and `<nowait>`, which are accepted and do nothing more.
  A key that starts a longer mapping waits for the rest, up to `timeoutlen`
  (a second), and the hint at the bottom of the window lists what can follow:
  press `<Space>` and wait to see your leader mappings.
- **Editora's commands:** `<Action>(id)`, as in IdeaVim, or `<Cmd>id<CR>`. The
  [Commands](/commands) page lists every command with its id.
- **`<expr>` mappings and `let`:** the right-hand side of an `<expr>` mapping
  is an expression, and its value is the keys. For example,
  `nnoremap <expr> j v:count ? 'j' : 'gj'` and `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Expressions have numbers and strings (with `"\<Esc>"` for a key), `?:`,
  `&&`, `||`, comparisons including `=~`, arithmetic, `.` and `..`, indexing
  and slicing, `v:count`, `v:count1`, `v:searchforward`, `v:register`, options
  (`&ignorecase`) and variables set with `let g:name = …`. The functions are
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (and `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` and a
  few more. Vimscript functions of your own (`function!`) are not read.
- **One file for every editor:** lines Vim mode cannot use are skipped and
  counted once, in the message log; plugin and display lines (`Plug`,
  `syntax`, `colorscheme`, `autocmd`, …) are passed over quietly. Lines inside
  `if has('editora')` (or IdeaVim's `has('ide')`) are read and other `if`
  blocks are not, so `if has('nvim')` sections stay Neovim's.

## Surround and windows

vim-surround's commands are built in (`:set nosurround` turns them off):

| Keys | Does |
| --- | --- |
| `ysiw)` | Surround a word with `(` `)`; `ys` takes any motion or text object |
| `yss]` | Surround the line's text |
| `cs"'` | Change the surrounding `"` to `'` |
| `cst<em>` | Change the surrounding tag to `<em>` |
| `ds(` | Delete the surrounding parentheses, and the spaces inside them |
| `S"` in visual mode | Surround the selection (on lines of their own in `V`) |

`(`, `[` and `{` surround with a space inside, `)`, `]`, `}` (or `b`, `r`,
`B`) without; `<` or `t` asks for a tag.

`Ctrl+W` followed by `s` or `v` splits the editor, `w`, `p` or `h j k l`
moves to the other half, `q` or `c` closes the split, and `o` keeps only this
one. `Ctrl+W` is Editora's in normal mode until you give it to Vim in
**Settings → Keymaps → Vim**.

## Several carets

With several carets (added with `Alt`+click, **Add Cursor Above/Below**, or
**Select All Occurrences**), a normal-mode command runs at every caret:

- `x`, `dw`, `ciw`, `yss)`, a count, a register or `.` work at each caret, and
  `u` undoes them all at once.
- A command that starts insert mode (`A`, `o`, `cw`) types at every caret, and
  `Esc` brings every caret back one character, as Vim's does. A second `Esc`
  leaves one caret.
- Visual mode, the `:` command line, search with `/` and `?`, undo and
  recording a macro are about the window, not a caret. They run once, at the
  primary caret, and the other carets go.
- A yank at several carets keeps the last one's text in the register.

## Text fields

A text box for writing, such as the commit message, a pull request's or a
note's body, or the agent's prompt, has Vim's modes too. It starts in insert
mode, so you can type straight away. `Esc` gives normal mode, where the text
gets a light tint, and the status bar shows the mode while the box has the
keyboard. With nothing half-typed, a second `Esc` does what it does without
Vim (closes the dialog), and `Tab` still moves to the next control. `u` is the
box's own undo. Registers, options and your vimrc's mappings are the editor's.
Commands that act on files, such as `:w`, do nothing there.

A one-line field, such as Find, the command palette or a prompt, has no
modes. It gets the editing keys of Vim's command line: `Ctrl+W` deletes the
word before the caret, `Ctrl+U` everything before it, `Ctrl+H` one character,
and `Ctrl+R` followed by a register name puts that register in. Each works
only while the insert-mode table below gives that key to Vim. Every other key
types, as usual.

## Tool windows

In a tool window's list, tree or table, such as the Project tree, Structure,
Bookmarks, Problems or the Git log, Vim's motions move the selection:

| Keys | Does |
|------|------|
| `j` / `k` | Down / up a row, with a count (`5j`) |
| `h` / `l` | In a tree: collapse or go to the parent / expand or go in |
| `gg` / `G` | The first / last row; `5G` row 5 |
| `Ctrl+D` / `Ctrl+U` | A page down / up |
| `o` | Open the row, as `Enter` does |
| `/` | Go to the tool window's filter field, when it has one |

Each key does what the matching arrow key or `Enter` does in that tool window,
so its own handling still applies. Every other key is the tool window's, as
without Vim, and `Esc` drops a half-typed count.

## Sneak and easymotion

vim-sneak and vim-easymotion are built in, and off until you turn them on, as
in IdeaVim. Use `:set sneak` and `:set easymotion`, or keep your vimrc's
`Plug 'justinmk/vim-sneak'` and `Plug 'easymotion/vim-easymotion'` lines,
which turn them on.

- **Sneak:** `s` and two characters jump to where they come next, and `S` to
  where they came before. It works over lines, a count picks a later match, and
  matching is case-sensitive, as vim-sneak's default. `;` and `,` repeat the
  last sneak (until an `f` or `t`), and `s` then `Enter` does it again. After an
  operator it is `z` / `Z` (`dzab` deletes up to `ab`), and in visual mode
  `s` / `Z`. While it is on, `s` and `S` are no longer Vim's substitute
  commands; use `cl` and `cc`.
- **easymotion:** `<leader><leader>` followed by `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` or `gE` labels every visible word (**Go: AceJump Word**). `j` or `k`
  labels every visible line, and `f`, `F`, `t`, `T` or `s` asks for a
  character first. Type a label to jump. The labels cover the whole visible
  text, not only one direction, and they don't follow an operator.

## Control keys

Some Control keys mean one thing to Vim and another to your keymap: `Ctrl+D`
scrolls in Vim and adds the next match in VS Code, `Ctrl+P` moves up in Vim and
opens files in most editors. **Settings → Keymaps → Vim** lists every Control
key Vim mode knows, for normal mode and for insert mode, and lets you give each
one to Vim or to Editora; **Keymap: Set Vim Control Key…** (`vim.setControlKey`)
does the same from the palette. A key given to Editora does whatever the keymap
above binds it to.

The defaults give Vim the keys its users reach for without thinking:
scrolling, redo, the jump list, increment and decrement, block selection, and,
in insert mode, deleting the word or the line before the caret. They leave
Editora copy (`Ctrl+C`), the command palette and files (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H`, and normal mode's `Ctrl+W`. Alt and ⌘ chords always stay
Editora's.

## What is not there yet

- Sneak's label mode, easymotion after an operator, and Vimscript functions of
  your own (`function!`), lists and dictionaries.
- `=` in Python and plain text.
- In text fields: block selections (a field has one selection), the search
  highlight, and `:` commands that act on files.
- Neovim's Lua plugins, which are out of scope.
