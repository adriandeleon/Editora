---
title: Projects, windows & files
description: Projects and multi-window, the Project tree, tabs, saving and reverting, file encodings, and external-change detection.
category: Workspace
order: 1
---

**On this page:** [Projects](#projects) · [Project Map](#project-map) ·
[Starting a project from a template](#starting-a-project-from-a-template) ·
[Settings a project can commit](#settings-a-project-can-commit) ·
[Multiple windows](#multiple-windows) · [Tabs](#tabs) ·
[Saving and reverting](#saving-and-reverting) ·
[File encodings](#file-encodings) ·
[External-change detection](#external-change-detection). Editor groups, tool
windows and focus modes are on [Layout, windows & focus modes](/docs/workspace-layout);
[Local file history](/docs/local-history) and [Trusted folders](/docs/trusted-folders)
have pages of their own.

## Projects

A project is a VS Code-style single-folder workspace: a root folder plus its
**own saved session** (open files with carets and pins, the active tab, folds,
the editor-group layout, and tool-window layout). Projects are **on by default**;
Settings → Workspace turns them off.

| Action | Command | Emacs key |
| --- | --- | --- |
| Open a folder as a project | `project.open` | `C-x C-p` |
| Switch project | `project.switch` | `C-x p` |
| New project from a template | `project.newFromTemplate` | (palette) |
| Edit this project's settings | `project.editSettings` | (palette) |

From the [file finder](/docs/navigation#the-file-finder) (`C-x C-f`), `C-d`
opens the highlighted folder as a project too.

The **Project** tool window shows the folder tree with keyboard navigation, a
filter that searches the whole project by file name, per-file-type icons, and
right-click actions: new file, **new folder**, new from template, rename, reveal,
**Reveal in Map**, open terminal, Show Local History, and Git stage/revert. A
folder's menu also has **Find in Folder…** and Git ▸ **Show Git History**.
Typing in the filter highlights the first match, so Enter opens it and Down
moves on from there. The **project root has its own menu** too (with rename
omitted so you can't move the whole project).

The filter searches every file in the project, however deep, and never lists
`.git`. A path such as `core/v1/types.go` narrows a common name. Search
Everywhere, the Project Map's search and the tree's filter share one list of the
project's files, kept current as you work, and rank matches the same way: the
name as you typed it first, then the project's own source, then vendored code,
then tests. So each of them finds the same file first.
From the keyboard, **F2** renames and **Delete** deletes the selected file, and
the **Menu key** or **Shift+F10** opens the selected row's context menu (also in
the Bookmarks, Notes, TODO, Git Log, and Structure tool windows). Renaming or
moving a file or folder keeps its bookmarks, personal notes, breakpoints, fold
state, and other per-file settings.
Bookmarks and notes are scoped per project. Closing a project returns you to the
global, no-project session.

A folder on another machine can be a project too: connecting to it over SFTP
opens it as a project in its own window. See
[Remote folders as projects](/docs/remote#remote-folders-as-projects).

**Delete** moves files to the system trash on Linux and macOS, and the
confirmation says which will happen. Windows deletes permanently, as does any
file the trash cannot take; a permanent delete asks with **Cancel** as the
default button.

Select several files and folders in the tree with Ctrl/Cmd- and Shift-click, and
drag them onto a folder to move them, with open tabs following to the new path; a
name conflict is skipped rather than overwritten, and a folder can't be moved into
its own subtree. Dragging a single file moves it at once; dragging a **folder** or
**several items** asks first. **Undo Move** in the tree's right-click menu puts the
last drag-move back. **Delete** acts on the whole selection at once: unsaved files
get one Save/Discard/Cancel decision before the batch begins, and Editora records
a Local History copy of each text file (up to 5 MB) before removing anything.

Files open in any editor tab carry an accent marker in the tree; the active file
uses a stronger marker. A file or folder menu can also add a first-line bookmark
or Personal Note directly, with compact indicators showing both annotations.

With no project open, the Project tool window becomes a
**Current Folder** explorer rooted at the active file's parent directory, and
follows the focused tab as you switch files. The [Project Map](/docs/project-map)
window does not follow it: it stays on the folder it was opened on.

### Project Map

The **Project Map** shows the project on a spatial canvas in a window of its
own: Miller-style columns of folders, a file's structure, and read-only code
cards that answer Go to Definition, Find Usages and the other code questions
beside the map. Open it with **Map** beside the Project tool window's search
field, `Alt+Shift+1` (`⇧⌘1` on macOS, `C-c o m` in Emacs), or
`project.toggleMapView`. See [Project Map](/docs/project-map) for the whole
guide.

### Starting a project from a template

**New Project From Template** (`project.newFromTemplate`) creates a new folder
from a multi-file template and opens it as a project in its own window; see
[Starting a project](/docs/snippets-templates#starting-a-project).

### Settings a project can commit

A project can carry a `.editora/settings.json` file with values that override
your own for anyone who opens that project, so they travel with the repository:

- how its files are edited: indent style, tab size, rulers (also by language),
  wrapping for code and for prose, trimming trailing whitespace and ending
  files with a newline on save, and the spell-check language;
- the command each build tool runs, and the program of the Java, Python and
  JavaScript debuggers;
- **which language server to run for a language, and whether to run it**, and
  the Bash server's options such as ShellCheck's arguments and shfmt's style
  (see [Bash server options](/docs/shell#bash-server-options)).

One repository can then use two-space indentation and a JDK 17 language
server while another uses tabs and a JDK 25 one, and nobody has to flip a
global preference when switching between them.

The values apply only once the folder is trusted: run *Project: Trust This
Project's Settings* (`lsp.trustProjectSettings`), or use **Trust Folder…** in
Settings. A file's `.editorconfig` rules still come before the project's
values.

In a project window, Settings has an **Edit settings for All projects | This project: name** switch
at the top. Choose **This project** (the window's title then names the project
too) to change the project's values on the same rows you use for
your own; the change is written to `.editora/settings.json`. In **All projects**, a row
the project sets says "Overridden by this project", and in **This project** it says
"Set for this project" and offers **Use my setting**.

**Project: Edit Project Settings…** (`project.editSettings`) creates the file
with an example and opens it. Appearance, keymap and fonts stay personal,
because checking out a repository should not rearrange somebody else's editor.
The whole list, the file's keys and the trust rules are in
[Configuration](/docs/configuration#inside-a-project). Run configurations have
their own shared file, described in [Run & debug](/docs/run-debug).

## Multiple windows

When projects are enabled, **each project opens in its own window**, with its own
tabs, tool windows, and session. The window's project picker acts as a window
switcher: choosing a project focuses or opens that window. The set of open
windows is remembered and restored on the next launch. With projects disabled,
Editora stays a single window.

Everything in a window acts on that window's project, whichever window you used
last: Git, *Project: Edit Project Settings…*, exporting and importing run
configurations, where a new file is offered and where the file finder starts, a
template's `${projectName}`, snippet variables such as `$WORKSPACE_FOLDER`, the
AI agent's working folder, and finding the files of a stack trace. A recent
file that belongs to another open project opens in that project's window.

Launching Editora again while it is running hands the launch to the running
editor instead of starting a second process. Start with `--new-instance` when
you want a separate one; see the [command line](/docs/cli).

## Tabs

Tabs are draggable to reorder and can be **pinned**. The tab strip, the
switcher, and the Open Files picker all show the same unsaved-file marker. Close
the last tab and the editor is left empty (it doesn't recreate an Untitled
buffer). Two open files with the same name show their folder in the tab
(`pom.xml · core`, `pom.xml · web`); the suffix appears when the second opens
and goes when it closes.

When you quit, close a window or close several tabs at once, and more than one
file is unsaved, one question names them all: **Save All** (the default),
**Discard All**, or **Ask About Each** to decide file by file. Quitting asks once
for all windows together. If a file cannot be saved, nothing closes and its tab
comes to the front; the files saved before it stay saved.

Image, PDF and hex tabs are tabs like any other: their right-click menu has
Close, Close Other Tabs, Close All Tabs, Close Unmodified Tabs, Close Tabs to the
Left and to the Right, Reveal in Map, Reveal in File Manager, Open Terminal Here,
Copy Path and Pin Tab, and a pin is kept across a restart. A diff, a pull request
review, a Markdown preview, a terminal moved to the editor, Welcome and Doctor
have the Close rows too, after their own. A tab's tooltip is the file's full path
and, under it, its Git status ("Git: modified", "Git: untracked"), and image, PDF
and hex tabs are tinted by that status as editor tabs are.

A file you're only *glancing* at, for example while arrowing through a picker
or following a definition, lands in a single reusable **preview tab**, shown in italic, so
browsing costs one tab rather than one per glance. Editing it, or opening it
explicitly, makes it permanent. See
[preview tabs](/docs/code-navigation#preview-tabs).

Closed a tab by mistake? **Buffer: Reopen Closed Tab** (`buffer.reopenClosed`)
brings back the file whose tab you closed last, with the caret where it was.
Run it again for the one before, up to the last 20 tabs closed in the window
during this session. A file deleted since is skipped, and a file that is open
again is simply focused. It counts the tabs you close yourself (the close
command, *Close Others* and the other tab-menu closes, or a tab's **×**), not the
ones that go when a window closes or you switch projects, and it brings back
files only, not diff or preview tabs; an image, PDF or hex tab comes back in the
viewer it was in. It is `Ctrl+Shift+T` (`⇧⌘T` on macOS) in
the VS Code, Sublime Text and CUA keymaps, and it is in the **File** menu
under Open Project. IntelliJ IDEA's `Ctrl+Shift+T` stays Go to Test, so there,
as in the Emacs keymap, it is a palette command.

## Saving and reverting

| Action | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Save every modified file in the window | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Throw away unsaved changes and read the file again | `file.revert` | (palette) | — |

The **Emacs key** column is the default Emacs keymap; **Other keymaps** gives
the chords the CUA, Sublime Text, VS Code and IntelliJ IDEA keymaps bind (— where
none does). On macOS those mostly use ⌘ for Ctrl; the
[keybindings reference](/keybindings) lists every keymap.

**File: Save All** saves every modified file open in the window, in all its
editor groups, exactly as *File: Save* would for each one, so a file that needs
administrator rights, the Markdown on-save fixes and the check for a file changed
on disk all apply. Untitled buffers are skipped. When it is done, one line in the
status bar gives the count: how many were saved, how many could not be, and how
many untitled buffers were skipped. In VS Code's keymap it is `Ctrl+K S` (`⌥⌘S`
on macOS), and it sits in the **File** menu under Save As.

**File: Revert File** reads the file again from disk. It asks first only when
that would discard unsaved changes, and [Local History](/docs/local-history)
keeps a copy of them. The caret, scroll position and folds stay where they were,
and the file is read in the [encoding chosen for it](#file-encodings), if any. An
untitled buffer or a file that no longer exists on disk has nothing to revert to,
and the status bar says so. It is in the **File** menu under Save as
Administrator.

## File encodings

Editora reads a file as UTF-8 unless a byte-order mark or a `charset` rule in an
[`.editorconfig`](/docs/editorconfig) says otherwise. A file that is not valid in
that encoding still opens without losing a byte: it is shown through a
single-byte stand-in (Windows-1252 or ISO-8859-1), and the status bar draws its
encoding in the **warning colour**, with a tooltip saying the real encoding is
unknown. Until you reopen it in its real encoding, the file refuses a save that
would re-encode it. If you type a character the stand-in cannot store, the
status bar names the character and its line, and the file can be saved again
once it is removed.

Click the encoding in the status bar (*Buffer: Change Encoding…*,
`buffer.chooseEncoding`) to fix it, or use the two commands it offers from the
palette:

| Action | Command |
| --- | --- |
| Read the file again in another encoding | `buffer.reopenWithEncoding` |
| Choose the encoding the file is written in | `buffer.saveWithEncoding` |

The list puts about 45 common encodings first, grouped by script (Unicode,
Western, Central European, Cyrillic, Greek, Turkish, Hebrew, Arabic, Baltic,
Vietnamese, Thai, Japanese, Chinese, Korean and DOS), with Shift_JIS, EUC-JP,
ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 and KOI8-R among them,
followed by every other encoding available. The list is the same on every
operating system.

- **Reopen with Encoding…** reads the file from disk again in the encoding you
  pick. If the bytes are not valid in it, nothing changes, and the status bar
  names the first line and column that could not be read. With unsaved changes
  it asks first, and Local History keeps a copy of them.
- **Save with Encoding…** sets the encoding the file is written in from its next
  save, whatever the `.editorconfig` says. The tab shows as modified until you
  save; picking the encoding the file already has on disk makes it clean again.
  If the text holds a character the encoding cannot store, the command refuses
  and names the character and its line, and a save that meets such a character
  later refuses too, rather than quietly writing UTF-8. For a file whose
  encoding Editora could not detect, reopen it in the right encoding first.

The encoding you choose is **remembered for that file**: it is used the next time
you open it, after a restart and when a session is restored, it follows the file
when you rename it, and it works for [remote files](/docs/remote) too. If the
file later stops being valid in that encoding, Editora forgets the choice and
says so in the status bar. A crash-recovery copy keeps a choice that had not been
saved yet.

The **File Information** tool window (`tool.fileInformation`) shows the file's
encoding.

None of the three has a default key or a place in the **File** menu; reach them
from the status bar or the palette, and bind them in Settings → Keymaps if you
use them often.

## External-change detection

When a file changes on disk under you, Editora notices on window focus and tab
switch and prompts to reload or keep your version. When the buffer has unsaved
edits, the prompt says so and **Keep Mine** is the default, so pressing Enter
keeps your version; without unsaved edits **Reload** is the default. The Project tree also
re-scans on focus so files added or removed outside the editor show up, keeping
your expanded folders and selection, and a folder is listed afresh each time you
open it.

A file **deleted** outside Editora keeps its tab and its text: the tab is marked
unsaved, the status bar says the file no longer exists on disk, and auto-save
does not write it back. Save it yourself to recreate the file.

A [remote project](/docs/remote)'s folder is watched on its host when that host
[may run commands](/docs/remote#allowing-a-host-to-run-commands), so a
`git pull` or a build there updates the Project tree, Git, language servers and
an open file that changed, as for a local folder. A host with `inotifywait`
reports changes at once; others are checked every few seconds.

A project whose tools run in a container is watched here, since a bind-mounted
folder is this machine's own. A project inside a WSL distribution is watched
from inside the distribution while its tools [run there](/docs/remote#outside-changes-in-wsl),
because Windows cannot watch the `\\wsl.localhost` share.

## More on the workspace

- [Layout, windows & focus modes](/docs/workspace-layout): editor groups and two views of a file, tool window layout, the Welcome page, Zen and Simple UI focus modes, and the window chrome and toolbar.
- [Local file history](/docs/local-history): every save kept on your machine, with labels, diffs against the current text, restoring a version or a deleted file, and its limits.
- [Trusted folders](/docs/trusted-folders): what Editora asks before it runs a folder's own code: builds, language servers that load a project's build, and schemas it fetches.
