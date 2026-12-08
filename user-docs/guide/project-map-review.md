---
title: "Project Map: notes, changes & trails"
description: "Notes on cards, recent changes and owners, reviewing changes, dependencies and metrics, working sets, trails, large folders and exporting the map."
category: Workspace
order: 7
---

Part of the [Project Map](/docs/project-map): what the map layers over a project, and the sets, trails and pictures you keep from it.

## Notes on cards

Select text in a preview card (a file's or a declaration's) and a small bar
appears over the selection with **Add Personal Note**; the note prompt opens over
the Map window and names the file and lines. The same shortcuts that add a note
or toggle a bookmark in an editor (`C-c n` and `C-c m` in the Emacs keymap) work
inside a focused card on that card's file.

The **Notes** button before **Open** counts the notes on what the card shows and
sticks them beside it as small editable sheets, each tied by a connector to its
line, which is marked in the note's amber.

- The keymap's caret keys work in a sheet as in the editor's Notes box (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` in the Emacs keymap), and so
  do they in a note card.
- A sheet's **×** takes that one note off the card; it stays saved and comes
  back the next time the card shows its notes.
- Up to two stacks of sheets fit beside a card; the rest gather in one **+K
  more notes** sheet that opens the file's note card.
- Notes follow changes made to the file outside Editora; one whose text can no
  longer be found is marked orphaned.
- While **Hide all open Personal Notes** is on, the Notes button says so.

A file's Personal Notes badge on the map, and **Personal Notes** in its row's
menu, open the file's card with its notes already out. A folder's notes open in
a note card of their own. In a note card, each note is headed by its line;
click the heading to open the file there.

## Recent changes and owners

⋯ → **Show recent changes** warms each row by how often it changed in the last
90 days, with a heat bar along the foot of the row. Hover a row to see how many
commits touched it and who changed it last. The option is off by default.

- Merges are left out, and a very long history is read only up to a limit, so
  the Map stays quick; a renamed or moved file keeps its history.
- A folder is never warmer than the folder it is in.
- A shallow clone counts only the history it holds, so a clone of one commit
  shows no heat.
- When there is nothing to show (a shallow clone, no Git history, no commits in
  the window) or only the newest commits were read, turning the option on says
  so in the Map's status line.

If the project has a `CODEOWNERS` file (in `.github/`, the root, `docs/` or
`.gitlab/`, with GitLab sections and their default owners) or Kubernetes-style
`OWNERS` files, each row's tooltip says who owns it, and who reviews it when an
`OWNERS` file names reviewers. A folder whose `OWNERS` file names only reviewers
shows them as reviewers, and its owners come from the nearest folder above that
names approvers. Teams and aliases show as the file writes them: everything is
read from the project's own files, with no network, and an edited owner file is
read again.

The [Project overview](/docs/project-map#project-overview) card adds both: **Most changed (90
days)** lists the folders where most of the work happens, counting commits to
each folder's own files and leaving out generated, vendored and ignored folders,
and **Owners** lists who owns the project and its top-level folders. A card's
status line ends with the last change to its file or declaration; in a shallow
clone, a change older than the clone's history reads *before this shallow
clone's history*.

**Declaration History**, in a declaration card's **Git** ▸ submenu or a
Structure row's menu (`projectMap.declarationHistory`), opens a card beside it
that lists every commit that changed that method, class or field, newest
first, with how many commits and authors and who added it.

- Under the list, **Changes** shows what the picked commit changed in it, and
  **Blame** shows who last changed each of its lines.
- `Enter` or a double-click (or **Open Commit**) opens the commit's diff of the
  file in the editor.
- Lines not committed yet have no history, and the card says so.

## Reviewing changes

⋯ → **Review Changes** (`projectMap.reviewChanges`), or **Show Changes**
(`projectMap.changes`) on a changed file or folder, opens the **Changes** card:
every file changed against HEAD below the Map's folder, untracked ones too, with
the lines each adds and removes, and under them the picked file's diff, its
lines numbered as in the old and the new file and the words a changed line
changes marked.

- `F7` / `Shift+F7`, the arrows, or your keymap's Next / Previous Change keys
  (`git.nextChange`, `git.previousChange`) typed on the Map step through the
  hunks of every file.
- `Enter` on a line opens that file's card at it, `Ctrl+Enter` (**Open in
  Editor**) the editor, and **Compare with HEAD** the side-by-side
  [diff](/docs/diff-merge#diff-viewer).
- The card follows the Git status as you save and commit; **Refresh** asks Git
  again.

**Review a branch.** The card's **Against** menu chooses what the working tree
is compared with: *Uncommitted changes (against HEAD)*, *This branch, since it
left* the default branch, or *Since it left another branch*. The last two show
everything your branch changes, committed or not, as a pull request does. The
branch's changed files get a stripe on the map, and the folders holding them a
muted one, with a tooltip that says so. **Compare with base** opens the editor's
diff of a file against the commit where the branch left.

## Dependencies and code metrics

**Dependencies**, in a folder's or source file's menu on the Map or in a code
card's menu, and ⋯ → **Project Dependencies**, open a card that shows what a
file or folder uses of the project and what uses it.

- **Around** draws it in the middle, what uses it on the left and what it uses
  on the right, **Files** one box per file or **Folders** one box per folder,
  with what is on both sides marked **⇄**.
- For a folder, **Inside** shows how its parts use each other as a matrix
  ordered so that cycles stand out.
- Press anything (a box or a cell) to list the import lines behind it, and
  press a line to open it; `Enter` moves the card onto a file or folder, and
  `Backspace` goes back.

The card reads the files' imports in Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby and Dart, without a
build or a language server.

⋯ → **Show dependencies of the selection**
(`projectMap.toggleDependencyOverlay`) tints the rows the selected file or
folder uses (violet), the rows that use it (olive) and the rows on both sides
(amber), folders included, so a collapsed folder still shows that something in
it is involved. The tooltip says which side a row is on, and the status line
how many files each way. It reads the same imports as the Dependencies card and
is remembered per workspace.

**Code Metrics**, in a folder's menu on the Map, or ⋯ → **Project Code
Metrics**, opens a card listing the folder's files (**Files**) or its
subfolders added up (**Parts**), with their lines of **Code** and
**Comments**, their **Complexity** (decision points: `if`, loops, `case`,
`catch`, `&&` and `||`, `?:`) and their **Changes**, the commits of the last 90
days.

- **Hotspot** scores code that is both complex and often changed, 100 for the
  hottest, and the hottest come first; without Git history, the most complex
  do.
- Any column sorts. The summary gives the folder's totals and its code by
  language.
- `Enter` opens a file's card or looks inside a subfolder, and `Backspace` goes
  back.

## Working sets

A working set is a view of the Map you can go back to.

- **Save one.** Choose ⋯ → **Working sets** ▸ **Save Current As…** and give it
  a name. It keeps the open folders, the selected row, the zoom and pan, and
  the open cards with their Structure columns, pins, caret and scroll position,
  and the answers asked from them (references, callers and the rest, with their
  edges and **+N more** list), which come back without asking the language
  server again. Saving under a name you already used replaces that set.
- **Show it again.** Pick the set from the same menu. It comes back as a
  restart would: the search is cleared, a playing trail ends, the cards you
  have open now close, and the set's folders and cards come back at the zoom
  and pan you saved. Anything deleted since is dropped.
- **Delete** ▸ removes one.

### Several working sets at once

- **Add to Map** ▸ *set* (or **Project Map: Add Working Set to Map**) opens a
  set's cards beside the cards you have open, without closing anything, as a
  **group**: its cards sit inside a soft outline of the group's colour, with a
  chip naming it at the top left. Add another set and it comes as a group of
  its own. Only as many cards as **Most Open Cards** allows open; none of yours
  closes for them, and the status line says how many were left out.
- **Move a group** by dragging its chip, or with `Alt` and the arrow keys
  while the chip has the keyboard.
- **The chip's menu** (click it, or its context menu): **Save Group** saves the
  group's cards as the working set of its name (when a working set of that
  name, in any case, already shows something else, it asks before replacing
  it), **Tidy Group** moves its cards
  off one another, **Close Group** closes them (pinned cards stay), **Ungroup**
  keeps the cards and drops the outline, and **Colour** ▸ picks one of six
  colours.
- **Cards join their group.** A card you open from a grouped card — Go to
  Definition, callers, references — joins that card's group. A card's
  **Card** ▸ menu has **Move to Group…** (a group on the map, or a new one you
  name) and **Remove from Group**.
- **Gather Cards** keeps each group together, a row of its own.
- The groups, their colours and their cards come back after a restart.

Working sets are kept per workspace, and the menu lists only the sets of the
folder the Map shows. They need a local folder.

## Trails

A trail is a guided tour of the code. It is kept in the project's
`.editora/map-trails/` folder, so the team can commit it and everyone gets the
same tour.

- **Make a trail.** Choose ⋯ → **Trails** ▸ **New Trail…** and give it a name.
  Then open a card on the code you want to show and choose **Add This Card as a
  Stop**, from the card's menu or from ⋯ → **Trails**. Write a note for the stop,
  or leave it empty. A stop keeps the card's file and its lines: a declaration
  card's declaration, else the lines you selected, else the lines in view.
- **Play it.** Choose ⋯ → **Trails** ▸ **Play** and the trail's name. A bar at
  the top of the map shows *Stop 3 of 9* and the stop's title, with **‹ ›** to
  step, or `Ctrl+Right` / `Ctrl+Left` (`⌘` on macOS) from the map, the bar
  or a note. The palette commands *Project Map: Next Trail Stop*
  (`projectMap.trailNext`), *Previous Trail Stop* (`projectMap.trailPrevious`)
  and *Close Trail* (`projectMap.trailClose`) do the same and can be bound to
  keys.
- **Each stop** opens its card at the stop's lines, with your note stuck beside
  it; a card you pin during a stop stays open when the tour moves on. If you
  close the stop's card, the bar's title says *(card closed)* and clicking it
  shows the stop again.
- **End it** with the bar's **×**, or `Escape` on the map or in the bar. The
  tour ends before any card closes, and leaves the last card open.
- **Edit it.** **Edit** in the bar or in ⋯ → **Trails** opens the trail's
  stops in a card over the map. **Move Up** and **Move Down** (`Alt+Up` /
  `Alt+Down`), **Remove** (`Delete`), **Rename…** and **Note…** change a stop;
  **Play from Here** (`Enter`, or a double-click) starts the tour at it, and
  **Rename Trail…** renames the trail. Each change is saved at once, unless
  the file changed on disk meanwhile (a pull, say): then the editor shows the
  trail as it is now and saves nothing.

### Trail files

- A new stop goes to the trail you made, played or edited last; with none yet,
  Editora asks for a new trail's name first.
- A trail file can be named or renamed by hand.
- A stop whose file is gone, or whose lines are past the end of its file, says
  so in the status line.
- A trail file that cannot be read is listed with the reason and left alone,
  and one written by a newer Editora, or with more than 200 stops or fields
  Editora does not know, plays but cannot be edited.
- Trails need a local folder.

## Large folders

- **A local project.** A column lists its **whole folder**, up to 50,000
  entries, so you can scroll a folder of thousands of files from top to bottom.
  Whole folders list at most 60,000 rows between them; past that, a folder ends
  in **+N more…**.
- **An [SSH project](/docs/remote).** A column shows up to **300 rows** of a
  folder and ends in a **+N more…** row that loads the next 300; after it
  loads, the selection continues at the first new row.
- A column's header reads *shown/total* whenever a filter or a limit hides
  rows, and its own filter searches the whole folder, not only the rows already
  loaded.

The map as a whole shows at most **1,200 rows**; a long folder counts as one
screenful of them, so it does not crowd out the other columns. The column you
are reading keeps its rows when other columns open.

- When the limit is reached the status line says so, and a folder that does
  not fit stays open with a **Not loaded** row until you close a column; when
  there is no other column to close, type in the long folder's filter to find
  the rest.
- An empty or unreadable folder opens a column that says so (an unreadable one
  in the status line too).
- A folder on a slow or stalled mount shows **Not responding** instead of
  holding up the map; the Map does not wait for it again.

The Map lists a folder again only when it has changed. Opening a file from the
Map or moving between Editora's windows does not re-read your folders, and
coming back from another program only checks which ones changed. On an SSH
project a folder's listing is reused for 30 seconds.

Files sort in natural order (`note-2` before `note-10`) here and in the Project
tree. A folder whose names are all hashes (a fuzz corpus, a cache, an object
store) sorts in plain character order, so you can scan for a hash prefix.

## File management

The map works on **one row at a time**: its context menu, `F2` and `Delete` act on
the selected file or folder, with the tree's New, Rename, Delete and move actions.
Renaming to a name that is taken says so, and a rename that only changes case
works on case-insensitive disks. Multi-select and drag-to-move are in the
[Project tree](/docs/workspace#projects), not the Map. Preview and note cards follow a
file you rename or move inside Editora.

## Printing and exporting the map

**Print…** and **PDF…** in the options menu, or *Project Map: Print…*
(`projectMap.print`) and *Project Map: Export to PDF…*
(`projectMap.exportPdf`), output the **whole map**, not only the part on screen,
with the current flow, filters, open branches and column positions. The columns
are light whatever the theme.

- Open preview, note and Overview cards, what is stuck on them and their
  connectors are printed where they stand on the map, as they look on screen;
  the pages grow to take in a card beyond the columns.
- A map that is wider than tall goes on a landscape page.
- A map slightly too big for one page is shrunk a little, with labels no
  smaller than 6 pt; a larger one is split across several pages, and the
  status bar says how many. One print or PDF makes at most 40 pages: a bigger
  map is shrunk to fit them, and the status bar says so.
- A long folder is output as its first 300 rows and a **+N more** row, not
  every file.
- The PDF is searchable: every name on it is text, so a PDF viewer's find,
  select and copy reach it.

The Print Preview and the Save dialog open over the Map window. See
[Print & PDF export](/docs/print-pdf) for the preview and the Save dialog.

⋯ → **Export** ▸ saves the map as an image:

- **PNG…** saves the whole map, including the parts scrolled out of view, as it looks at the
  current zoom and at twice its size, with the cards and their connectors but not the zoom bar or
  the overview. A very large map is saved smaller, up to 8,192 pixels a side.
- **SVG…** saves the whole map, laid out as Print and PDF lay it out, with every
  name as text you can search and copy. It leaves the open cards out.

The Save dialog opens over the Map window in the project folder, and the status
line says where the file went.
