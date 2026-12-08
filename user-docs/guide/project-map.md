---
title: Project Map
description: Browse a project as columns on a canvas, preview files in cards, search the map, and find your way with the overview.
category: Workspace
order: 5
---

The Project Map shows the project on a spatial canvas, in a **window of its
own**: one column per folder, a file's structure past it, and read-only code
cards that answer the editor's code questions beside the map. The
[Project tool window](/docs/workspace#projects) keeps showing the tree.

## Quick start

1. Press `Alt+Shift+1` (`⇧⌘1` on macOS, `C-c o m` in Emacs) to open the Map window.
2. Click a folder to open its column; click a file to open it in the editor.
3. Click a file's **eye**, or press `Shift+Enter`, for a read-only preview card.
4. Type in **Search the map…** (`Ctrl+F`, `C-s` in Emacs) to find any file, `@declaration` or `%text`.
5. `Alt+Left` / `Alt+Right` step back and forward; **?** lists every gesture and key.

## Keyboard

The canvas is fully keyboard-navigable.

| Key | Result |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` on macOS, `C-c o m` in Emacs) | Open or close the Map window, from anywhere |
| `Alt+F1` (`C-c o r` in Emacs) | Reveal the active file on the Map, from anywhere |
| Arrow keys | Move along the flow (into a folder, a file's structure or a declaration; back to the parent) and among siblings |
| `Ctrl+N` / `Ctrl+P` | Select the next or previous sibling |
| `Page Down` / `Page Up` | Move ten rows, stopping at the end of the column |
| `Home` / `End` | Select the first or last row of the column (`Shift+Home`: the first row of the first column) |
| Typing a name | Jump to the next row in the column whose name starts with what you typed |
| `Enter` or `Space` | Open the selected file or a declaration's card, or expand or collapse the selected folder |
| `Shift+Enter` | Open or close the selected file's or declaration's preview card |
| `Backspace` | Select the parent (the project folder from the first column) |
| `Alt+Left` / `Alt+Right` | Go back or forward through the places you visited |
| `Ctrl+F` (`⌘F` on macOS, `C-s` in Emacs) | Focus the Map's search field |
| `F3` / `Shift+F3` | Step to the next / previous search match |
| `/` | Focus the current column's filter; `Enter` there returns to the map on the first match |
| `Ctrl+0` (`⌘0` on macOS) | Fit the whole map |
| `F2` | Rename the selected file or folder |
| `Delete` | Delete the selection, as in the tree |
| Menu key or `Shift+F10` | Open the selected row's context menu, with Preview, Structure, Personal Notes, Dependencies, Close Column and Close Other Branches |
| `Alt`+arrows / `Alt`+`Shift`+arrows | In a focused card: move it / resize it |
| `Ctrl+F` (`⌘F` on macOS, `C-s` in Emacs) | In a focused card: find in the card; `Enter` / `Shift+Enter` or `F3` / `Shift+F3` step through the matches |
| `Alt+Page Up` / `Alt+Page Down` | In a declaration card: show the previous / next declaration of the file. In a file card: move the caret to the declaration before / after it |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` on macOS) | While a trail plays: the next / previous stop |
| Menu key or `Shift+F10` | In a focused card: open its menu at the caret (see [Reading code in a card](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (Emacs and IntelliJ keymaps; `⌘7` in IntelliJ on macOS) | In a focused card: open its Structure column and move into it, or back to the card |
| `F12` / `Shift+F12` (CUA and VS Code keymaps) | In a focused card, or on a declaration row: Go to Definition / Find Usages, answered as cards on the Map |
| `Ctrl+Shift`+arrows | Move the keyboard to the nearest card in that direction, from a card or from the selected row |
| Recent Files key (`Ctrl+E` in IntelliJ, `Ctrl+R` in VS Code) | Switch to another open card by name |
| `F7` / `Shift+F7` | The next / previous change in the Changes card |
| `Escape` | In a card: close its find bar, then the card. On the map: end a playing trail, close open cards (not pinned ones), then clear the search (your place stays; `Alt+Left` goes back to before it), then return to the editor window |

These keys reach the map in every keymap while it has focus, including the
chords a keymap binds to something else, such as `Ctrl+N` or `Ctrl+0`. `Tab`
moves only between controls you can see.

**Every row and button of the Map is a command.** The ⋯ menu's options and
items, the filters and **Clear**, the zoom bar, the search results' arrows and
list, a column's Show hidden, lock and close, the rows of a row's, a
declaration's and a card's menus, a card's buttons, find bar and gutter, and the
bars and menus of the Changes, History, Dependencies, Code Metrics and Symbol
Graph cards each have a *Project Map:* command (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Run them from the Command Palette, or give them keys under Settings →
  Keymaps; a menu row shows its key.
- Each acts on what the Map's keyboard is on: the selected row, the card, the
  place in a card.
- Working sets, trails, the breadcrumb's places and the open cards are picked
  from a list (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Where the row or button would do nothing, the Map's status line says why.

## The Map window

Click **Map** beside the Project tool window's search field, press
`Alt+Shift+1` (`⇧⌘1` on macOS, `C-c o m` in Emacs), or run *Project:
Open / Close Project Map Window* (`project.toggleMapView`) to open it; if it is
open already it comes forward. The key and the command work even with the
Project tool window closed, and close the Map window when that is the window in
use.

![The Project Map window: columns for the debug, java and src folders, one column titled main / java / com / example / shelf for a chain of single-child folders with Shelf.java selected, the file's Structure column, and a column listing the Shelf class's record, field, constructor and methods](/screenshots/docs/project-map.png "The Project Map follows the open file: one column per folder, single-child folders chained into one column, and a file's Structure past it.")

- **Its own window.** The Map window is resizable and can sit beside the editor
  window or on another screen. It does not stay above the editor window:
  opening a file from the Map brings the editor window forward. It closes with
  its editor window or project.
- **Remembered.** Whether the window was open, where, and whether it was
  maximized is remembered per workspace, so a workspace that last had the Map
  open reopens it, even with the Project tool window closed.
- **Without a project**, the Map stays on the folder you opened it on while you
  open files and switch tabs; close and reopen it to map the current tab's
  folder.
- **Its own status line.** Everything the Map has to tell you appears in the
  status line under the map, not in the editor window: a folder it cannot read,
  the row limit, what the search found, and the outcome of a move, an undo or a
  delete.
- **Help.** The **?** button lists every mouse gesture and key, including cards,
  notes, the search and how to find where you are, in your language.
- **Screen readers** read the rows on screen as a tree, and the selected row has
  the reader's focus. They announce its states, the folder it is in, its place
  among the visible rows and, during a search, which match it is ("match 2 of
  14").

## Columns

The map shows the project as Miller-style columns: selecting a folder reveals
its children in the next column, and several open branches sit side by side
without mixing together.

The first column lists the project's own files and folders under the project's
name. Click that title (or the first breadcrumb) to select the project folder,
and right-click it for the folder's menu.

A chain of single-child folders, such as `src/main/java/com/acme` in a Java
project, opens with one click and shows as **one column** titled
`src / main / java / com / acme`; every folder of the chain is still in the
breadcrumb.

- **Click a file** to open it in an editor tab. If you would rather select files
  with a click and open them with a double-click or `Enter`, turn off **Single-click
  opens files** in the ⋯ menu.
- **Click a folder** to select it and show its column; clicking a folder that is
  already open selects it and brings its column into view. A folder's
  **chevron** expands or collapses it, and a column's **×** closes that branch
  (a whole folder chain at once).
- ⋯ → **Collapse All** tidies the map down to the path you are on: it closes
  every column but the first and the ones that lead to the selection, with the
  cards opened from them. A row's **Close Other Branches** keeps just the way to
  that row.
- ⋯ → **Flow** sets the direction: left-to-right (the default), right-to-left,
  top-to-bottom, or bottom-to-top. Connector direction and arrow-key navigation
  change together, and the flow is remembered per workspace.
- Drag a column header to reposition it and use its lock to prevent accidental
  movement. The lock shows only while you use that column (the pointer is over
  it or the keyboard is in it) or once it is locked.
- Columns size themselves to the longest loaded name, up to a limit. A longer
  name is shortened where it differs from its neighbours, keeping its
  extension, so similar names stay apart; the tooltip has the full name.
- Ignored, dependency (`node_modules`), vendored and generated files and folders
  are **drawn dimmed**, and their tooltip says why. ⋯ → **Hide ignored and
  generated** takes them off the map.
- Click a file's **Structure icon**, just before the eye, to open a column of
  its classes, methods or headings. See [File structure](/docs/project-map-code#file-structure).

Hidden (dot) files follow **Settings → Workspace → Show hidden files in the
project tree**, which is on by default: `.github/`, `.editorconfig`,
`.gitignore` and `.env` are project files. The repository's own `.git` is never
listed, with the setting on or off. A column's **Show hidden** checkbox
overrides the setting for that folder only.

### Panning and zooming

- Drag anywhere to pan, including from a row, and use the mouse wheel to zoom
  around the pointer; `Shift` or `Alt` with the wheel pans instead.
- **Fit**, **Center selection** and **Reset** recenter the layout. Zoom runs
  from 15% to 225%, so Fit can show even a big map.
- Below 60% the columns become **labelled blocks**: each row is a bar, matches
  are in the accent colour, and each column is labelled with its title, how
  many items it lists and how many match.
- The overview in the corner can be clicked or dragged; it stays on the map and
  is hidden in small windows. When the zoom bar or the overview covers a row
  under the pointer, it fades and lets the pointer through to that row.

### Filters

Filter globally by open, unsaved, Git-changed, bookmarked, Personal Notes,
**Problems** or **TODOs** state and by file type. Matches and the folders that contain them
stay prominent while everything else fades (still readable), or drops out with
**Hide unmatched**. The Git chip includes the files inside a new, untracked
folder. **Clear** turns the filters off and clears the search. Every non-root
column also has a fuzzy name filter and a **Show hidden** checkbox.

**Hide unmatched**, a checkbox in the filter row, takes the rows a filter
doesn't match off the map instead of fading them, so only the matches and the
folders that lead to them stay. With no filter active it does nothing.

- Hidden rows are always counted: an amber **N rows hidden** badge appears
  beside the checkbox, and each column's header count reads *shown/total* (for
  example `1/5`).
- An italic *N hidden* line sits under the column's rows, or on its empty row
  when nothing in the column is left.
- **+N more…** and **Empty folder** rows stay, and a hidden folder's open
  columns disappear with it.
- Uncheck the box to bring the faded rows back. The choice is remembered per
  workspace.

### The options menu

The **options (⋯) menu** holds, in three groups:

- the options **Keep current zoom**, **Focus new column**, **Single-click opens
  files**, **Compact folder chains**, **Compact rows**, **Hide ignored and
  generated**, **Show recent changes**, **Show dependencies of the selection**,
  **Follow the debugger**, **Show callers as cards**, **Push cards aside**, **Hide all open Personal
  Notes**, **Always select opened file**, **Flow ▸** and **Most Open Cards ▸**;
- **Reveal Active File**, **Project overview**, **Project Dependencies**,
  **Project Code Metrics**, **Review Changes**, **Open cards**, **Tidy Cards**,
  **Gather Cards**, **Collapse All**, **Working sets ▸** and **Trails ▸**;
- **Print…**, **PDF…** and **Export ▸**.

Keep current zoom, Focus new column, Single-click opens files, Compact folder
chains, Follow the debugger, Show callers as cards and Push cards aside are on by default; every on/off option except
Hide all open Personal Notes is remembered per workspace.

With Keep current zoom and Focus new column, opening a folder preserves the
current scale and brings its new column into view, and a new card is centred in
the window. Turning zoom preservation off restores fit-to-content when the map
expands.

**Compact rows** fits more rows on screen; each column then shows its filter,
Show hidden and lock only while the pointer is over it, it holds the selection,
or one of them is set.

### Row menus

Right-click a node for **Preview**, **Show Structure**, **Personal Notes**,
**Close Column** and **Close Other Branches**, then the same New, Maven, rename,
delete, reveal, terminal, Local History, and Git actions available in the tree.

- A file's menu adds **Related Test / Subject**, and a folder's adds **Find in
  Folder…** and Git ▸ **Show Git History** (see
  [Following the code](/docs/project-map-code#following-the-code)).
- A file or folder also has **Copy Permalink**; a folder or a source file
  **Dependencies**, a folder **Code Metrics**, and a changed file or folder
  **Show Changes** (see [Dependencies and code metrics](/docs/project-map-review#dependencies-and-code-metrics)
  and [Reviewing changes](/docs/project-map-review#reviewing-changes)).
- Rename, New Folder, Delete, Undo Move and Reveal stay in the Map window and
  ask there; a folder or file made from the Map is shown and selected on it.
  The other actions bring the editor window forward.

## Preview cards

Click a file's **eye** (or select it and press `Shift+Enter`) for a movable,
resizable, syntax-highlighted read-only preview card in the editor's font;
click the eye again, or press `Shift+Enter` again, to close it.

- The preview uses unsaved buffer text when available, says so, and follows
  later edits. **Open** promotes it to a normal editor tab.
- A code card opens past the file's licence header.
- A file's Personal Notes badge opens its preview card with the notes stuck
  beside it (see [Notes on cards](/docs/project-map-review#notes-on-cards)). A folder's badge opens an
  editable note card for the folder.

![A read-only preview card for Shelf.java on the Project Map, opened past the file's column and joined to its row by a connector, showing syntax-highlighted Java, with the file's last change and the card's buttons in its header](/screenshots/docs/project-map-card.png "A preview card opens the way the map flows, past the file's column.")

Cards are for a glance beside the map; **Open** takes the file to the editor
for reading and editing. A card's lock says so: *Preview — read only; Open to
edit*.

### Where a card opens

A card, code or note, opens the way a new column does: past its row's column
the way the map flows (right of it when the map flows left to right, below it
when it flows down, and so on), level with its row, and past any column or card
already open there.

- A second card opened from a row of the same column lines up with the first:
  at the same left edge and below it when the map flows sideways, at the same
  top and beside it when it flows up or down.
- The map then pans to put the card in the middle of the window, with its row
  still in sight. This follows **Focus new column** in the options (⋯) menu, as
  columns do.
- With Focus new column off, the map never pans for a card: a card opens past
  its column when there is room in the window, and otherwise beside the
  column, level with its row, without covering the folders that lead to the
  file, the place where its next column will open, the zoom bar or the
  overview.
- A declaration card opened from a card's Structure column opens right of it,
  level with its row, and one opened from the map's Structure column opens past
  that column.
- **Move to Free Space** in a card's menu places it again.
- **Cards keep out of each other's way.** When a code card opens, or you
  drag it, resize it or move it with the keys, the cards it covers move aside
  across the map's flow (down or up when it flows across, right or left when it
  flows down or up), and in turn push the cards they then cover. The card you
  moved stays where you put it. A card that would be pushed above the map's top
  (or past its left edge) goes the other way instead, so its title bar stays in
  reach. Turn this off with ⋯ → **Push cards aside**;
  cards brought back from a working set or the last session never push.
- ⋯ → **Tidy Cards** moves the cards that cover one another until none does.
  Each moves across the map's flow (down when it flows across, right when it
  flows down or up), past the card it covered, with its Structure column and
  notes; cards that cover nothing stay where they are.
- ⋯ → **Gather Cards** sets every open card in rows in the window, the most
  recently used first, clear of the zoom bar and the overview: a quick way back
  to cards left behind by panning. Rows that do not fit go on below.

### Moving among cards

Preview and note cards sit on the map like columns: panning carries them along,
zooming scales them with the columns around them, and you can drag a card past
the edge of the window and pan back to it later.

- The overview marks every open card, and ⋯ → **Open cards** lists them, the
  most recently used first; click a mark or pick one to bring that card back
  into view with the keyboard in it.
- **Switch Card…**, first in that menu, or the Recent Files key typed on the Map
  (`Ctrl+E` in the IntelliJ keymap, `Ctrl+R` in VS Code's), lists the open cards
  by name, starting on the one you were in before: type to filter, `Enter` to
  go there.
- `Ctrl+Shift`+arrow keys move the keyboard to the nearest card in that
  direction, from a card or from the map's selected row; the map moves only
  when that card is partly out of view.
- With a card focused, `Alt`+arrow keys move it and `Alt`+`Shift`+arrow keys
  resize it. A card's resize corner stays under the pointer at any zoom.
- Cards, the zoom bar and the overview never hide one another. Each card also
  keeps a live connector to its source row.

### What a card shows

- Image previews support common bitmap formats.
- A binary file's card shows its size, type and date with **Reveal in File
  Manager** instead of its bytes.
- A very long file is coloured for its first lines, with the card saying how
  many. A card cut at its display limit says how much it shows (*Showing lines
  1–7,515 of 9,135*) and ends in a line, *Preview ends here; Open to read the
  rest*, that opens the file when you click it.
- A text or image card's own **−** and **+** buttons size its content on top of
  the map's zoom, so a card can stay readable when the map is zoomed out.

At most **eight cards** are open at once by default, previews and notes
together; opening one more replaces the one used least recently that is not
pinned. ⋯ → **Most Open Cards ▸** picks another bound (6, 8, 12, 16 or 24),
remembered per workspace; **Project Map: More Open Cards** and **Fewer Open
Cards** step through them. Lowering it closes the least recently used unpinned
cards over the new bound. A question answered as cards (Find Usages, callers…)
opens two fewer than the bound, six by default. Each open code card is a live
editor of its own, about 2.3 MB of memory, so a higher bound costs memory, not
speed. The Overview, Changes, History, Dependencies, Code Metrics, Symbol Graph
and Documentation cards are one of each and do not count toward the bound.

- **Pin** a card from its title bar, or with **Card** ▸ **Pin Card** in its menu, to keep
  it open until you close it with its own **×**: it is never closed to make
  room, and closing its folder, **Collapse All**, **Close Other Branches**,
  `Escape` on the map or a trail moving on all leave it open. When every card
  is pinned, a new card is refused, and the status line asks you to unpin one.
- **Find in a card** with `Ctrl+F` (`⌘F` on macOS, `C-s` in Emacs) while the
  card has the keyboard, or **Find in Card…** in its menu. A find bar opens
  under the title bar with *k of N*, previous and next, and **Aa** for match
  case. Every match is highlighted, the current one more strongly. `Enter` and
  `Shift+Enter` (or `F3` and `Shift+F3`) step through the matches. `Escape`
  closes the find bar with the match still selected; a second `Escape` closes
  the card.
- **Who changed it last.** In a Git project a card's status line ends with the
  last change to its file, or to a declaration card's lines: *Last change: Ada,
  3 days ago*. Hover it for the commit's subject. **Annotate**, in the card
  menu's **Git** ▸ submenu beside **Show Git History**, opens the file with
  [blame annotations](/docs/git#blame).

## Searching the map

The Map window has its own search field, **Search the map…**, at the top (the
Project tool window's field filters the tree only). `Ctrl+F` (`⌘F` on macOS,
`C-s` in Emacs) in the Map window jumps to it. The search covers **the whole
project**, up to 200,000 files and 64 levels deep, and answers as you type.

- Type a **name** to find files and folders. A folder match is selected and
  opened.
- Type part of a **path**, such as `core/v1/types.go` or `cmd/kube-scheduler`,
  to narrow a common file name; several words must all match the path. End the
  query with `/` to find only folders.
- Start with **`#`** to find files only, or with **`@`** to find declarations
  (`@NewScheduler`), as in [Search Everywhere](/docs/navigation#search-everywhere).
  A declaration is shown in its file's Structure column.
- Start with **`%`** to find **text in the files** (`%needle`) instead of their
  names. The files that hold it stand out on the map, and each step through
  the lines found opens the card of the declaration that holds the line, with
  the text selected. The next step replaces that card unless you keep it with
  `Ctrl+Enter`, move it or pin it. Find in Files (`search.inFiles`) typed in
  the Map window starts the same search, and **Find in Folder…** on a folder of
  the Map starts it limited to that folder; the status line names the folder
  searched.

The best match comes first: the exact name, then whole words, then partial
matches; a name in the case you typed; source before tests, fixtures, resources
and docs; your code before vendored code; and a top-level `README.md` before
nested ones. A one-character query only filters what is already on the map;
type at least two characters to search the whole project. The query also
matches the declarations in open Structure columns.

While a query searches, a **results strip** under the search field counts the
matches (*3 of 49*), with previous and next buttons and a drop-down list of every
match and its folder; folders and declarations are marked.

| Key (in the search field) | Result |
| --- | --- |
| `Enter` / `Shift+Enter` | Step to the next / previous match (both wrap) |
| `F3` / `Shift+F3` | The same, also on the map |
| `Ctrl+Enter` (`⌘Enter` on macOS) | Open the current match: a file in the editor, a declaration in its card |

Limits keep a broad search readable:

- The search keeps the best 2,000 matches and opens the folders of the **best
  30** only, so a broad search does not turn the map into a tower of columns;
  stepping to a later match opens its folders.
- During a search a column's **+N more** row reads **+N not matching**, so no
  match hides behind it.
- The status line says when more matched than were kept and when the search
  did not reach the whole project (it lists up to 200,000 files, 64 levels
  deep), and the strip then reads *partial*.
- When nothing matches, **No files match** names your query. While **Exclude
  .gitignore files and folders from search** (Settings → Search) is on, ignored
  files are not searched, and No files match says so.
- On an [SSH project](/docs/remote) the host lists the project's files with one
  command.

**Clearing the search keeps your place.** Press `Escape`, the field's **×** or
**Clear**: the row the search took you to stays selected, with the folders that
lead to it and any you opened during the search still open. **Back** returns to
where you were before you searched.

## Finding your way

**Back** and **Forward** (`Alt+Left` / `Alt+Right`) step through the **places**
you visited: files you opened or previewed, where a search landed, reveals,
breadcrumb jumps and rows you clicked, and the cards you
[followed the code](/docs/project-map-code#following-the-code) through, in the order you visited
them.

- A run of arrow keys is one step, so Back returns to where the run started.
- The same history answers the buttons, `Alt+Left` / `Alt+Right` on the map,
  and your keymap's Back and Forward (`nav.back`, `nav.forward`) typed anywhere
  in the Map window, a card included; they never move the editor.
- A card comes back with its caret where you left it, and one you have closed
  since opens again at that line.
- Right-click either button, or run *Project Map: History*
  (`projectMap.history`), for the list of places; a card's place says which
  line it was at.

*Project Map: Reveal Active File* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` in Emacs) opens the Map window, or brings it forward, and selects the
file you are editing.

- The **crosshair** button after the breadcrumb and ⋯ → **Reveal Active File**
  do the same, and **Show in Map** in
  [Search Everywhere](/docs/navigation#search-everywhere) does it for the
  highlighted file.
- To find any other file on the Map, right-click its editor tab, or the file in
  the Project tree, and choose **Reveal in Map**.
- Turn on **Always select opened file** in the ⋯ menu to have the Map follow
  every file you open. A Map opened with nothing selected starts at the current
  file.

A revealed row, like a search landing or a Back step, is shown a third of the
way down with the folders that lead to it (zooming out to no less than 70% when
that shows more), and flashes briefly (not when the system's reduced-motion
setting is on).

In a column, **type the first letters of a name** to jump to it; a one-second
pause starts again, and the same letter again steps to the next row with that
initial. `Home` and `End` go to the column's first and last rows.

### Project overview

The first time the Map shows a folder in a session (not again when you close the
window and open it later in the same session), a **Project overview** card shows
its README, build system and modules, languages, top-level folders with their
file counts, likely entry points, and where the tests and docs are. Click any of
them to see it on the map.

- It opens before the project's own column, the way the map flows (left of it,
  right of it, above or below), and the map moves aside just enough to make
  room.
- Its **−** and **+** make its text smaller or larger, as a file card's do, and
  the next overview opens at the same size.
- Reopen it from ⋯ → **Project overview**; it does not count toward the eight
  cards.

Module folders carry a small package badge, and a folder's tooltip gives its
project-relative path and how many folders and files it holds.

### What the Map remembers

**The Map remembers your exploration** of a local project across restarts: the
folders you opened, the selected row, Back and Forward, the zoom and pan, and the
code cards you had open, with their place, size, Structure column, caret and
scroll position. The answers asked from a card (references, callers, a
definition and the rest) come back with their edges and their **+N more** list,
without asking the language server again.

All this is saved moments after it changes, so it survives a crash too. It
comes back the first time the Map shows that folder again; anything deleted
meanwhile is dropped. Note cards are not kept. To keep a view you want to come
back to on purpose, save it as a [working set](/docs/project-map-review#working-sets).

## More on the Project Map

- [Project Map: reading code](/docs/project-map-code): a file's structure on the map, reading code in cards, following definitions, callers and tests, hierarchies, problems and the debugger.
- [Project Map: notes, changes & trails](/docs/project-map-review): notes on cards, recent changes and owners, reviewing changes, dependencies and metrics, working sets, trails, large folders and exporting the map.
