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

## Turning it on

- On the Welcome page's first-run card, choose **Vim**. That turns Vim mode on
  over the VS Code keymap.
- Or turn on **Settings → Keymaps → Vim → Vim mode**, over whichever keymap is
  selected above it.
- Or run **Keymap: Toggle Vim Mode** (`vim.toggleVimMode`) from the palette.

While it is on, the left end of the status bar shows the mode (`NORMAL`,
`INSERT`, `VISUAL`, …), the command you are halfway through typing, and
`recording @a` while `q` records. In normal mode the caret is a block over the
character it is on. Click the mode to open Vim's settings.

Vim mode works in the text of the active editor, in both halves of a split.
The terminal, the Find bar and other text fields, tool windows and Project Map
cards keep their own keys. A read-only document can be moved around in but
not changed.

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
  through Editora's Toggle Comment), `gq` (fill, through Fill Region), and the
  doubled forms (`dd`, `yy`, `cc`, `>>`, `gcc`, `gUU`).
- **Motions:** `h j k l`, `w b e ge` and their WORD forms, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (and `50%`), `H M L`, `+ - _`,
  marks with `` ` `` and `'`, and searches with `/`, `?`, `n`, `N`, `*`, `#`.
- **Text objects:** `iw aw iW aW`, sentences `is as`, paragraphs `ip ap`,
  brackets `i( a( i[ a[ i{ a{ i< a<` (and `ib`, `iB`), quotes `i" a" i' a' i`
  a``, and tags `it at`.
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

`:` opens it in the status bar. `Up` and `Down` go through its history, `Tab`
completes a command's name, and `Ctrl+R` followed by a register inserts that
register. A range comes first, as in Vim: `%`, `.`, `$`, line numbers, `'a`,
`'<,'>` for the visual selection, `/pattern/`, and offsets such as `.,+3`.

| Command | Does |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Save, save all, close the tab, quit (unsaved files are asked about, as in Editora) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Open a file, revert, a new file, split the editor |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Substitute, with the `g`, `i`, `I`, `n`, `e` and `&` flags |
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

`:set` knows `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `number` and `wrap` (the last two are Editora's line numbers and
word wrap).

## Control keys

Some Control keys mean one thing to Vim and another to your keymap: `Ctrl+D`
scrolls in Vim and adds the next match in VS Code, `Ctrl+P` moves up in Vim and
opens files in most editors. **Settings → Keymaps → Vim** lists every Control
key Vim mode knows, for normal mode and for insert mode, and lets you give each
one to Vim or to Editora. A key given to Editora does whatever the keymap above
binds it to.

The defaults give Vim the keys its users reach for without thinking:
scrolling, redo, the jump list, increment and decrement, block selection, and,
in insert mode, deleting the word or the line before the caret. They leave
Editora copy (`Ctrl+C`), the command palette and files (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H`, and normal mode's `Ctrl+W`, which Vim mode has no window
commands for yet.
Alt and ⌘ chords always stay Editora's.

## What is not there yet

- A configuration file (a `.vimrc`), mappings, and a leader key.
- Plugins' commands: surround (`ys`, `cs`, `ds`), easymotion and sneak, and
  `Ctrl+W` window commands.
- `=` (reindent), the `c` flag of `:s`, `:registers` and `:marks`.
- Normal mode across several carets, and Vim in text fields and tool windows.
- Vimscript and Neovim plugins, which are out of scope.

Marks remember a line and a column, so an edit above a mark leaves it where
the line used to be, unlike in Vim.
