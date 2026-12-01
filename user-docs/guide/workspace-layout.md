---
title: "Layout, windows & focus modes"
description: "Editor groups and two views of a file, tool window layout, the Welcome page, Zen and Simple UI focus modes, and the window chrome and toolbar."
category: Workspace
order: 2
---

Part of [Projects, windows & files](/docs/workspace): how a window is laid out and how much of it you see.

## Editor groups: two files at once

The editor area splits into independent **editor groups**, each with its own
tabs and its own selection, so a header can sit beside its implementation or a
test beside what it tests.

| Action | Command | Emacs key |
| --- | --- | --- |
| Split the group to the right | `view.splitEditorRight` | (palette) |
| Split the group downwards | `view.splitEditorDown` | (palette) |
| Move the file to the next group | `view.moveToNextGroup` | (palette) |
| Focus the next group | `view.focusNextGroup` | (palette) |
| Merge every group back into one | `view.unsplitEditorGroups` | (palette) |

All five are bindable in Settings → Keymaps like any other command.

- Splits **nest**, so a side-by-side pair can hold a stacked pair and you can
  build an L-shaped layout. Splitting the **same** direction twice widens the
  existing row instead of chaining, which gives you three even columns rather
  than one column and a shrinking remainder.
- **Drag a tab onto another group** to move it there, or onto a group's **edge**
  to split that group and drop the file on that side; a translucent highlight
  shows where it will land.
- Closing the last file in a group **collapses** it, so you never end up looking
  at an empty pane.
- The layout is **saved with the session** and restored on the next launch. A
  file that has since disappeared does not leave a blank pane behind.

![Two editor groups side by side: Shelf.java on the left and ShelfTest.java on the right, each with its own tab strip, caret and scrollbar](/screenshots/docs/editor-groups.png "Split Editor Right: a test beside what it tests, each group with its own tabs.")

### Two views of one file

Separately from editor groups, you can split the *current file* into two views
of the same buffer, which is useful for reading one part while editing another. The two
can be combined.

Both views share **one undo history**: an edit made in one pane can be undone
from the other, exactly once, and undo moves the caret of the pane it was issued
in.

| Split | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Side by side | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Stacked | `view.splitHorizontal` | `C-x 2` | — |
| Unsplit | `view.unsplit` | `C-x 1` | — |

These commands are disabled on tabs that aren't text buffers: the Welcome and
Doctor pages and the image, hex, PDF and diff viewers.

## Tool window layout

Tool windows live on three stripes (left, right, and bottom), and you can
rearrange them without leaving the keyboard or reaching for a preference.

| Action | Command | Emacs key |
| --- | --- | --- |
| Maximize / restore the tool window | `view.maximizeToolWindow` | `C-x f` |
| Float it into its own window | `view.floatToolWindow` | (palette) |
| Open a second window on one side | `view.splitToolWindow` | (palette) |
| Close a focused tool window | `view.closeFocusedToolWindow` | `C-x 0`, or `M-g` while the tool window has focus |

Maximize and float also have a button each in the tool window's header, and the
header's right-click menu carries all three. Each acts on the focused tool
window, or on the only open one; with two open and focus elsewhere, the command
says so rather than guessing.

- **Maximize** expands a tool window over its split and toggles back. It is
  session-only and never saved, so a maximized window can't reopen
  next launch covering the editor.
- **Re-dock by dragging its stripe button** onto another stripe. Dropping it on
  an existing button inserts it before or after; dropping it on empty stripe
  space appends it to that side. A window that was open stays open on its new
  side.
- **Two windows can share a side**, for example Project over Structure. Use **Open in
  Split** from the stripe button's right-click menu, or `view.splitToolWindow`,
  which lists only the windows that could join a side right now. Left
  and right split vertically; the bottom splits **horizontally**, so that two
  consoles side by side both stay readable. A third window evicts
  the companion, not the primary. Opening a tool window any other way
  *replaces* the one on its side.
- **Floating** puts a tool window in its own window, owned by the editor. It
  floats above the editor, minimizes with it, and closes with it. Bounds are remembered,
  and reused only when they still overlap a screen, so a window saved on a
  since-detached monitor is re-centred rather than opened somewhere you can't
  reach. Closing a floating window closes the tool window; reopening it from the
  stripe docks it again.

Each tool window remembers **its own size**, rather than sharing one number per
side, and the whole layout is saved with the session.

A tool window's stripe button runs the window's command, so a button whose
feature is off, or the TODO window for a file with no matches, says why in the
status bar instead of opening. A window on screen hides on its button, and every
Tool Window command (Git Log and the build tools' included) hides its window when
run again. A button's tooltip follows its window's title.

**Settings → Tool Windows** lists the windows under **Left**, **Right** and
**Bottom**, in the order their buttons stand on each stripe. Each row has a
switch that shows or hides the window's stripe button, the side it docks on,
and ▲ ▼ to move it one place among the buttons shown on that side; the list
follows every change. The side of a hidden window can be set too. A window
whose feature is off (Project, Commit, Personal Notes, Problems, Debug) has its
row greyed out, with the Settings page that turns it on. The **Layout** row
says that the layout is saved per project (or per window when no project is
open), so other projects keep theirs, and that **Reset to Defaults** does not
change it. Its **Restore Default Layout** button puts every window back on its
own side, shown or hidden as on a fresh install, in the default order; it asks
first unless the layout already is the default.

![Settings on the Tool Windows page: a Layout row with Restore Default Layout, then the windows listed under Left and Right, each row with a switch, a side menu and up and down arrows](/screenshots/docs/settings-tool-windows.png "Settings → Tool Windows: show or hide each window's button, pick its side, and order the stripes.")

## The Welcome page

With no session to restore, Editora opens a **Welcome** page (a real tab).
Reopen it from **Help → Welcome Page** (`view.welcome`). From top to bottom it has:

![The Welcome tab with the Editora logo, a Start list (New File, Open File, Open Folder as a Project, Clone Git Repository, Command Palette) with shortcuts, and Recent Projects and Recent Files lists](/screenshots/docs/welcome.png "The Welcome page, with the Project tool window open beside it.")

- **Start**: New File, Open File, Open Folder (as a project), Clone Git
  Repository and the Command Palette, each with its shortcut when the keymap
  binds one.
- **Recent Projects**, newest first. Picking one opens or focuses that
  project's window. A project whose folder no longer exists is left out.
- **Recent Files**. Each row shows the file name, the project it belongs to
  (or the host of a remote file) and its folder: relative to the project, or
  starting with `~`. A long folder is shortened from its start. Right-click a
  row to copy its path or remove it from the list.
- **Remote Sites**: your saved SFTP sites; picking one opens the connect form
  filled in.
- **Customize**: the current keymap and theme; click either to change it. With
  the Emacs keymap it also explains the notation (`C-` is Ctrl, `M-` is Alt).
  On a first run, before there is anything recent, this block sits right under
  Start.
- **Help**: Documentation, What's New (the release notes of the version you
  run) and Doctor.

The first nine projects and files are numbered: press **1**–**9** to open one.
When the page opens, the first entry has the focus, so Enter opens it. Long
lists show five entries and a "Show N more" link.

Closing the last tab does not bring the Welcome page back. The editor area
shows a short list instead (Open File, Open Folder, Command Palette, Welcome
Page) with their shortcuts.

## Focus modes

- **Zen mode** hides the chrome for distraction-free writing, with a small
  floating "Z" to exit. Toggle it from the palette (`view.toggleZen`), `C-c z`,
  or start with the `--zen` flag.
- **Expert mode** is a lighter focus mode than Zen: it strips only the window
  chrome (the menu bar, toolbar, tab bar, breadcrumb, tool stripes, whitespace guides) but
  **keeps the full editor view**, line numbers, status bar, minimap, rulers,
  indent guides, and current-line highlight, so you stay oriented. Toggle it
  from the palette (`view.toggleExpert`), `C-c C-e`, Settings → Interface → Modes, the
  floating "E" button, or the `--expert` flag. Expert and Zen are mutually
  exclusive, and like Zen it's per-window and never changes your saved settings.
  With the menu bar merged into the title bar, only the menus leave; the window
  title and buttons stay. Commands stay on their keys and in the palette.
- **Simple UI mode** strips the editor to the essentials: it hides the extra
  toolbar groups, the tool-window stripe, the breadcrumb, the gutter, and the
  minimap, and turns off the heavier features (LSP, debugging, Git, multiple
  cursors) for a calm surface. Toggle it from Settings → Interface → Modes, the
  toolbar button at the right end beside Settings (it never moves into the
  overflow menu), the palette
  (`view.toggleSimpleMode`), or the `--simple` flag (session-only). Toggling off
  restores everything.

  It **keeps a menu bar**, reduced to File, Edit, Find, View and Help: the
  menus for features the mode switches off (code intelligence, running and
  debugging, version control, tool windows) are removed. The reduced View menu
  keeps the Simple UI mode toggle, so you can leave the mode the way you
  entered it.

  The right-click menus are trimmed the same way:

  - **Tab:** Save, Save As, Encrypt… (Lock File on an encrypted file), Print,
    Export to PDF, Close, Close Others, Close All, Reveal in Map (when projects
    are on), Reveal in File Manager, Copy Path and Rename. Unpin stays on a tab
    that was pinned before.
  - **Editor:** Comment / Uncomment, the spelling suggestions, Cut, Copy,
    Paste, Undo, Redo, Select All, Print and Export to PDF.
  - **Project tree:** New (a file or a folder), Rename, Undo Move, Delete,
    Reveal in Map and Reveal in File Manager.
  - **Preview** (Markdown, Typst, Markwhen, diagrams): the copy actions, Go to
    Source, Enlarge, Export to PDF and Print. Copy HTML and the other export
    formats are hidden.

  Git, Local History, the compare actions, Open Terminal, Pin, bookmarks and
  notes, External Tools and plugin items, and the Run, Debug, language-server,
  build, AI, Markdown and Typst submenus are left out. Turning Simple mode off brings every entry back.

## Window chrome

Each row of chrome can be hidden on its own under **Settings → Interface →
Window chrome**: the menu bar, toolbar, status bar, tab bar, breadcrumb and
tool-window stripe. (Hiding the tool stripe hides every tool window's button,
whatever the Tool Windows page says; the windows still open from their
keyboard shortcuts and the palette.)

**Merge the menu bar into the title bar** goes one further: the window is drawn
without a system title bar, and the menus, the window title and the system
buttons share that single row, which gives the editor a full bar of vertical
space back. Minimise, maximise, close, drag-to-move, double-click-to-maximise,
edge resize and snapping all stay the platform's own; only the position of the
menus changes. The window drags from the
title in the middle of the bar as well as from its empty parts.

It is **on by default** and **applies on restart**, because a window's style
is fixed once it has been shown. Turn it off for the system title bar with the
menu bar below it. **Linux and Windows only:** on
macOS the menus are in the system menu bar, so the checkbox is disabled, with a
note saying why. Also on the palette as `view.toggleExtendedWindow`.

The **breadcrumb** sits directly under the editor area, as wide as the editor.
It writes your home directory as a single `~` crumb, which still navigates
there. In a Markdown file it continues with the path of headings at
the caret.

In the **status bar**, indent, line endings and encoding are one segment
(`Tab 4 · LF · UTF-8`). Each part is its own click target, with its own tooltip
and command, and the segment appears only when a file is open. In a
Python file that mixes tabs and spaces the way Python rejects, the indent part
reads `Tab 4 · mixed indent` in the warning colour (see
[Editing](/docs/editing#python)). The encoding
is drawn in the warning colour when Editora had to guess it; see
[File encodings](/docs/workspace#file-encodings). A file whose
lines do not all end the same way reads **Mixed** with its dominant ending, for
example `Mixed (LF)`; see
[Files with mixed line endings](/docs/editorconfig#files-with-mixed-line-endings).

### The toolbar

**Settings → Toolbar** adds, removes and reorders the icons; right-click the
toolbar and choose *Customize Toolbar…* to drag them directly on the bar (drag
one off to remove it). *Restore Default Layout* puts it back.

The bar is two containers on one row. The **icon cluster** is what you
customize, and it is what collapses into the overflow chevron when the window
gets narrow. The **tail** is pinned to the right end and never overflows, so a
narrow window cannot hide the control that starts a run. It holds the
run-configuration selector with its Run, Debug and Stop buttons, the project
switcher, Open Folder, the build badges and Settings. The selector and its Run,
Debug and Stop buttons are not draggable items in Settings → Toolbar.

A button whose command cannot act (Save As with no file in front, Commit outside
a repository) is greyed out, as its menu row is. Each button is named after its
command, with its key in the tooltip, and Tab moves past the bar's buttons.

**Recent Files sits in the cluster**, between Save As and Undo, and can be
dragged elsewhere or removed like any other icon.

Its dropdown is as wide as the longest file name, up to a limit, with each
file's project label lined up in one column. Hover a row for the file's full
path. A row's trash icon asks before removing that file from the list, and the
question shows the full path, so two files with the same name are easy to tell
apart.

Cut, copy and paste are not in the default layout. They are catalog items you
can drag onto the bar.
