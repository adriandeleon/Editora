---
title: ADE (agent sessions)
description: A second Editora window built around agent sessions — a list of them across projects, each in a Git worktree of its own, with its plan, diff, terminal, files, tests and problems beside the transcript.
category: Integrations
order: 2
alpha: true
---

The **ADE** (agentic development environment) is a second kind of Editora
window, made for running coding agents. Where the IDE window is built around
your files, the ADE is built around **sessions**. A session is the ADE's name
for an agent chat, as the IDE's AI Agent panel calls it. The ADE lists them
across all your projects, shows the open session's transcript in the middle,
and beside it one side pane with what that session is doing — its plan, its
changes, a terminal in its folder, its tests and its problems.

It runs the same agents as the [AI Agent](/docs/ai#ai-agent) panel, in the same
Editora, over the same sessions. It is **alpha**: the header says so, and parts
listed under [Not there yet](#not-there-yet) are still to come.

## When to use it

| Use the AI Agent panel in an IDE window when… | Use the ADE when… |
| --- | --- |
| you work on the code yourself and ask the agent for help on the side | the agent does the work and you watch, answer and review |
| one session at a time is enough | several sessions run at once, in one project or several |
| you want the agent's edits in your open buffers right away | each session should work on a branch of its own, away from your files |
| you want to step through a debugger yourself, or need Spring tools or edit proposals in the session | you mostly read transcripts, answer approvals and keep or undo hunks |

You can use both. A session started in one shows in the other, and opening a file
from the ADE takes you to an IDE window.

## Before you start

The ADE runs the agent you set up for the AI Agent panel:

1. Turn on AI and the AI Agent. Both are off in a new Editora. While they are
   off, the ADE's empty window and the **New session** dialog show **AI is off
   in Editora** with a **Turn on AI** button, which turns on both, as
   **Enable AI** and **Enable AI Agent** in **Settings → AI** do (see
   [Turning it on](/docs/ai#turning-it-on)). The agent is a program on your
   computer: it sends your prompts, and the files it reads, to its provider
   (Anthropic, for Claude Code). **Start** stays off until AI is on. The
   empty window's card also has **Let the agents use Editora's tools**,
   ticked: sessions get Editora's own tools (diagnostics, code navigation, test
   results, the browser) with AI. Only the ADE's sessions can reach them: the
   [MCP server](/docs/mcp) for other programs stays as you set it in Settings.
   Untick it to start sessions without them.
2. Install an ACP agent and check its command under **Settings → AI Agent**.
   The ADE's empty window lists the agents it found on this computer. When it
   finds none, it says how to install Claude Code, with a link to this guide's
   page on setting up an agent.

The empty window's main button is the first step still to take: **Turn on AI**
while AI is off, none while no agent is found, and **New session** after that.
On a short window its column scrolls.

If AI is turned off later, opening or sending to a session says *AI is off, so no
agent can run*, with **Turn on AI** beside it.

When the ADE is the first window Editora ever opens, its empty window also asks
which keys your fingers know, as the IDE's Welcome page does: pick a keymap, or
keep the one there is.

### Standing instructions

Things you would tell every agent, every time (*run the tests before you say
you are done*, *never push without asking*), go in your standing
instructions. Run **ADE: Edit Standing Instructions** from the palette: it opens
`agent.md` in your Editora config folder, made from a short template the first
time. A project can add its own in `.editora/agent.md`, committed with it; where
the two differ, yours win. Every new session's agent gets both: Claude Code and
the Editora Agent in their system prompt, other agents ahead of the session's
first prompt. When a project has an `AGENTS.md` and no `CLAUDE.md`, Claude Code
is also told to read `AGENTS.md`, which it does not do by itself.

## Opening the ADE

There is one ADE window per Editora. Open it any of these ways:

- From an IDE window: **Window → Open ADE** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` on a Mac, `C-x 5 a` in the Emacs keymap). It opens on
  that window's project, or comes to the front if it is already open.
- From the command line: `editora --ade` opens the ADE alone, and
  `editora --ade --project DIR` opens it on a project. Files you name on the
  same command line open in an IDE window beside it. A second `editora --ade`
  while Editora runs brings the open ADE forward.
- At every start: **Settings → Workspace → Startup → Start with** picks what a
  plain `editora` launch opens: **IDE** (the default), **ADE (alpha)** or
  **Both**. **Window: Start With…** (`window.setStartWith`) sets it from the
  command palette. `editora --ade` opens the ADE whatever this says.

### Going back to the IDE

The ADE's header has a **Show IDE window** button, and **Window → Show IDE
Window** does the same. So does the chord that opened the ADE: `Ctrl+Alt+A`
flips between the two windows. It shows the IDE window on the folder of the
session you have open (its worktree, when it has one); with no session open, on the
ADE's project when [Projects](/docs/workspace) are on, else the IDE window you
used last, else a new one. **Window → Show IDE Window on the Project** opens
the session's project instead of its worktree.

A worktree opens in the IDE as a temporary project: it is not added to your
Projects list, and it is forgotten when its IDE window closes. A project you
already had for that folder is the one used, and it stays.

### How the two windows relate

- **One list of sessions.** The ADE's sidebar and the IDE panel's
  [Chats](/docs/ai#chats) list are the same list. A session added, renamed,
  archived or deleted in one shows in the other at once.
- **One agent per session.** A session an IDE window runs shows live in the ADE:
  both show the same transcript, and a prompt typed in either goes to the same
  agent. Reopening, in the IDE, a session that the ADE runs brings the ADE forward
  on that session instead of starting a second agent.
- **Files open in the IDE.** A file link in the transcript, and **Show in IDE**
  in the side panes, open the file in the IDE window for its folder, opening
  one if needed.
- **Edits meet your buffers.** When the agent changes a file you have open in
  an IDE window, the change goes into that window's buffer, undoable. A file
  that is not open is written on disk, with a [Local History](/docs/local-history)
  copy taken first.
- **Quitting.** Editora quits when the last window of either kind closes:
  closing the last IDE window leaves the ADE running, and closing the ADE with
  no IDE window open quits. **File → Quit** asks "Quit Editora?" and says how
  many agents are working and which terminals run a program, as they stop
  with it, then asks about unsaved files in IDE windows as usual; with only the
  ADE open it asks only when something runs. Closing the ADE while sessions are
  working asks first (**Close and stop**), and so does archiving a working
  session (**Archive and stop**); the sessions stay in the list.

The ADE remembers its size, place and column widths, and for each session the
side pane you left open and its width. The side pane starts closed, so the
transcript has the room: a new session starts with it closed, and it opens only
when you ask (see [Side panes](#side-panes)).

### The first run

While the ADE has no session at all, its middle column lists your **recent
projects**: up to seven IDE projects, the one you used most recently first,
each with its folder and the branch it has checked out, under the start
screen's box (see [Starting one](#starting-one)). Pick one to choose it there,
the keys in the box, **Other folder…** for any other folder, or **New
project…** to make one (see [New project](#new-project)). Tab reaches each
row, and while the keys are in the list, `1` to `9` press the numbered rows.
A screen reader reads each row as its project, folder and branch. The list goes
once you have a session; the start screen is always there.

## The window

![The ADE window: the sessions sidebar lists five sessions, one under Needs you, three under Editora and one under web; the open one is working, its header showing its branch and Working 0:14, its task list pinned above the transcript with two of four tasks done, then the prompt, the agent's reply and the step it is on above the composer; the Plan pane on the right shows the same four tasks with their priorities](/screenshots/docs/ade-window.png "Five sessions in two projects. The open one is working in its own worktree, with its plan beside it.")

- **The sessions sidebar** on the left lists your IDE projects, each with its
  sessions.
  **Window → Toggle Sessions List** (`Ctrl+Shift+.`) hides or shows it.
- **The transcript** in the middle shows the open session, with the
  [session header](#the-session-header) over it and the composer under it.
  With the [split view](#two-sessions-side-by-side) open, it shows two sessions
  side by side, each with its own header.
- **The side pane** on the right shows one pane at a time, chosen from the
  rail of buttons at the window's right edge. It is closed until you open it;
  the rail's badges say what each pane has meanwhile.
- **The header** carries the menus (File, Session, View, Window, Help), the
  title, the **Alpha** pill and **Show IDE window**. On a Mac the menus are on
  the system menu bar. The title names the session you have open and its project
  (*hello — calc*, or *hello — No project*). While sessions wait on you, an amber
  **⚠ 2 waiting** pill sits beside **Show IDE window** and the window's title
  starts with *(2 waiting)*, so the taskbar shows it too; click the pill to go
  to the next one (**Session: Go to Next Waiting on You**). The count also
  shows on Editora's icon in the macOS Dock and in Linux docks that draw counts
  (Ubuntu's, Dash to Dock, KDE); on Windows the taskbar button flashes when a
  session starts waiting while the window is behind others.
- **The status bar** shows messages on its left, in amber when a session waits on
  you and in red for an error. **View → Message Log** keeps them all.

**View → Command Palette** (`Ctrl+Shift+P`, `⇧⌘P` on a Mac, `M-x` in Emacs)
lists the ADE's commands, named as the menus name them and with the keys that
run them here; **Jump To…** (`Ctrl+K`, see [Finding in sessions](#finding-in-sessions))
lists your sessions and projects with them. **Help** has the **ADE User Guide** (this page), **Keyboard
Shortcuts** and **Report a Problem…**, which work with no IDE window open. `Alt+PgDn` and `Alt+PgUp` (`C-x o` and `C-x O` in
Emacs) move the focus between the sidebar, the transcript and the side pane.

### Density, reading width and zoom

**Settings → AI Agent → ADE sessions** has two choices for how the window reads:

- **Density**: **Comfortable** (the default) or **Compact**, which tightens the
  sidebar's rows, the transcript, the headers, the composer and the side pane's
  rail, so more fits on a small screen. **View → Toggle Compact Density** flips
  it too, and every ADE window follows.
- **Reading width**: how wide the agent's answers run. **Narrow** (600 px),
  **Normal** (720 px, the default), **Wide** (960 px) or **Full** (the
  transcript's whole width). Your prompt, the line that sums up the agent's work
  and the code blocks stay in the same column.

`Ctrl+=`, `Ctrl+-` and `Ctrl+0` (your keymap's text zoom keys) zoom the window
in, out and back to 100 %, as **View → Zoom In Interface**, **Zoom Out Interface** and **Reset Interface Zoom**
do. The zoom is Editora's one UI zoom, so the IDE window's menus and panels grow
with it; in the IDE window those keys still zoom the editor's text. The reading
width grows with the zoom: Normal at 125 % is 900 px wide.

## Sessions

A session is one agent conversation: its transcript, its agent and the folder it works
in.

### Starting one

With no session open, the middle column asks **What should the agent do?**
Type the task in its box and press **Enter** (**Shift+Enter** adds a line).
Paste a screenshot or drop files on the box to send them with the first
prompt, as in a session's box; a picture alone is enough to start.
**More options…** takes them into the New session dialog, under **First
prompt**, where × takes one off.
The chips under the box say where and with what it runs; click one to change
it:

- **The project**: your IDE projects, the other folders your sessions use,
  then **Other folder…** and **New project…** (see [New project](#new-project)).
  It starts on the project of the row you are on in the sidebar, else on the
  one the IDE has active or you used last.
- **from main**: the branch a new worktree starts from. It shows while the
  worktree is on.
- **New worktree** / **In the folder**: whether the session gets a Git
  worktree of its own (see [Worktrees](#worktrees)). It shows only for a folder
  in a Git repository, and it starts as you left it in that folder. In a
  repository with no commit yet it says **In the folder · no commit yet**:
  there is nothing to cut a worktree from until you commit once.
- **The agent**: one of the agents set up in **Settings → AI Agent**; one not
  found on this computer says so.
- **Model** and **mode**: they show once the agent has offered some.

**A setup check.** When you choose a folder, Editora checks what a session
there needs, as **Doctor** would: the agent's program, the GitHub CLI (`gh`)
or GitLab CLI (`glab`) signed in when the folder's repository is on GitHub or
GitLab (the PR pane and Auto-fix use it), a Chrome-family browser for Preview
in a web project, and the language servers and JDK the project's build files
call for. If something is missing, one line under the box says what and how
to fix it, with **Open Doctor** to open Doctor in the IDE. It never stops you
from starting. Each folder is checked once; after you fix something, press
**Refresh** in Doctor and the next check looks again.

The session starts as the dialog below would start it, and the keys go to its
box. **Start from an issue…** starts a session from one of your repository's
issues (see [Start from an issue](#start-from-an-issue)). Under the box are the
sessions that **need you** and your **recent sessions**; click one to open it.

Press **New session** in the sidebar, or `Ctrl+Shift+N` (**Agent: New
Session**; `Ctrl+Alt+J` in the IntelliJ IDEA keymap, `⇧⌘U` on a Mac), to show
the start screen from anywhere, even over a session you have open; **Esc**, or
the link at its top, takes you back to that session.
`Ctrl+Shift+U` works too, except in a text field on Linux, where the input
method takes it for typing a Unicode character.

**More options…** under the box, or **New Session with All Options…** in the
command palette, opens the New session dialog with what you typed. It asks
for:

- **Project folder**: your IDE projects by name, in the sidebar's order, then
  the other folders your sessions use, then **None** for a private, empty folder
  that only this session uses. **Other folder…** picks another. The dialog opens
  on the project of the row you are on in the sidebar, or of the session you have
  open. With neither, it opens on the project the IDE has active, else on the
  one you used last. The setup check's line shows under it, as on the start
  screen; there, **Open Doctor** closes the dialog first.
- **Own worktree**: whether the session gets a Git worktree of its own (see
  [Worktrees](#worktrees)). It shows only for a folder in a Git repository.
- **Agent**: one of the agents set up in **Settings → AI Agent**.
- **Model** and **Mode**: what the agent starts with. **Agent default** leaves
  it to the agent; the other choices are what that agent offered the last time
  it ran in the ADE (Ask, Edit, Plan and Auto for the Claude Code CLI even
  before that). Each is set as your last new session with that agent was. The
  agent is put in them before the first prompt reaches it, so a session
  started in Auto does not stop to ask on its first turn. If the agent no
  longer offers the choice, the session starts in the agent's default and the
  status bar says so. Before an agent has run in the ADE, a line under the two
  rows says its models and modes show there once it has started a session.
- **First prompt** (optional): sent as the session starts. **Enter** starts
  the session; **Shift+Enter** adds a line. **From issue…** under it attaches
  one of your repository's issues (see below).

![The New session dialog: Project folder Editora, Own worktree switched on with the branch name readme-badges cut from master, Agent Claude Code, Model and Mode at the agent's default, Extra folders, which this agent does not take, a first prompt with From issue… under it, and the Cancel and Start buttons](/screenshots/docs/ade-new-session.png "A new session in its own worktree, on agent/readme-badges.")

Press **Start**. In a folder you have not [trusted](/docs/trusted-folders),
Editora asks you to trust it first, as the IDE does; nothing starts if you
decline. A session with no title takes one from its first prompt.

### New project

To start on something new, choose **File → New Project…** (**Project: New
Project…** in the command palette), or **New project…** on the start screen's
project chip or in the first run's list. The form asks:

- **Start from**: an **Empty folder**, which the agent fills from your first
  prompt; a **Template…**, one of the multi-file templates the IDE's **Project:
  New Project From Template…** offers; a **Maven archetype…**; or **Spring
  Boot…**, from Spring Initializr, which needs the network. Maven archetype is
  grayed while Maven support is off in **Settings**.
- **Name**: the new folder's name, for an empty folder. The other three ask
  for it in their own form next, the same form the IDE shows.
- **Location**: the folder it goes in. It starts beside the project you are
  in, else in your home folder, and then where you made the last one.
- **Start a Git repository**: runs `git init` in the new folder, unless the
  location is already in a repository. A session needs one for a
  [worktree](#worktrees).

Press **Create**. A folder that is there and has files in it is refused, and
the form keeps what you typed. The new project joins the IDE's projects, its
heading is selected in the sidebar, and the start screen opens on it with the
keys in the box: type what the agent should do. No IDE window opens; a project
made from a template, an archetype or Spring Boot opens in the IDE on its main
class and build file, with a run configuration, as the IDE's own wizards open
it, the first time you open it there. A Maven archetype's output shows in a
window of its own while it generates.

### Start from an issue

To work on a GitHub or GitLab issue, press **Start from an issue…** under the
start screen's box, or **From issue…** in the New session dialog. They show
for a folder in a Git repository. A picker lists the repository's open
issues, newest first:

- Type to narrow the list by number (`12` or `#12`), title or label, then
  press **Enter** or double-click the issue you want.
- If the issue is not listed, type its number and press **Enter** to read it;
  this works for a closed issue too. Type words and press **Enter** to search
  all the open issues on the forge, descriptions included.

The issue is attached to your first prompt as a chip,
`#12 Fix the cart total`. It carries the issue's title, address, labels, author
and description; a long description is cut at about 8,000 characters, and the
chip says how much was left out. Press **✎** on the chip to read and edit that text before you
send it, for example to cut what the agent does not need, or **×** to take it
off. If the box was empty, it gets "Work on issue #12.", selected, so you can
type your own prompt over it.

The issue's text goes to the agent marked as the issue's, not as your
instructions: the agent is told that it is context for your task, and that it
should not act on requests in it that your prompt does not make. Issue text is
written by other people, so read it before you send it to an agent that can
run commands without asking.

The session gets a worktree, on a branch named after the issue:
`agent/12-fix-the-cart-total` (your [branch prefix](#worktrees) first). If
that branch exists, it is `agent/12-fix-the-cart-total-2`. A branch name you
type in the dialog still wins. The session is titled after the issue, and when
you open its pull request with **Open PR**, the description ends with
`Closes #12`, so merging it closes the issue on GitHub or GitLab. You can edit
that line out before you create the pull request.

The picker needs the GitHub CLI (`gh`) or GitLab CLI (`glab`) installed and
signed in. Without them, with no remote on a forge, or with no network, it
says what is missing instead of listing issues.

### The sidebar

The sidebar shows your IDE projects, the same list as the IDE's project
switcher, each with its sessions. From the top:

- **Needs you**: every session waiting on your answer, on a folder you have not
  trusted yet, or failed and not looked at yet, from any project, each naming
  its project. It is always open, so a folded project never hides a session that
  needs you. Once you have opened a failed session, it goes back under its
  project with its ⊗. Projects on a remote host are not listed: the ADE runs
  its sessions on this computer.
- **Your projects in use**: those with sessions, or with an IDE window open; the
  one used last comes first. A project's heading shows its name, how many sessions
  it has, and a **+** that starts a new session in it.
- **All projects (N)**: your other IDE projects, folded until you open it.
  While no project has a session yet, as on a first launch, it is open, so you
  see where to start one.
- **Other folders**: sessions in a folder that is not an IDE project. **Add as
  project** on a folder's heading adds it to the IDE's projects; Editora never
  does that by itself. A project you remove in the IDE keeps its sessions; they
  move here.
- **No project**: sessions in a private folder.

Fold a heading with its arrow, a double-click, or `Left` and `Right`; Editora
remembers what you fold. Right-click a heading for **New Session Here**,
**Open in IDE**, **Add as Project** and **Collapse**.

While a session works, the ring at the start of its row and the state pill in
the session header pulse gently. When a session you are not looking at
finishes its turn, its row lights up once in the accent colour (red if it
failed); when one begins waiting on you, in amber. Nothing moves, and the list
does not scroll to it. To keep the ADE still, turn on **Reduce motion in the
ADE** in **Settings → AI Agent → ADE sessions**; with it off, the ADE follows
your system's reduced-motion setting.

**Filter sessions** at the top matches session titles, folders, branches and
project names, and opens every heading while you type. Typing a letter in the
list goes to the filter, and Backspace takes the last one back off; Backspace
never archives. The **Active / Archived** switch at the top of
the sidebar lists your archived sessions instead of the active ones (**Session:
Show Archived** flips it); **Needs you** stays on top in both. A session you
start while the filter hides it clears the filter, so it is listed and
selected.

**Window → Open ADE** in an IDE window opens the ADE on that window's project,
with its newest session selected. The IDE's Chats list says how many of the
project's sessions the ADE has (**2 in ADE**); click it to do the same.

In a group, pinned sessions come first, then the newest. Each row shows the session's title,
a second line with how long ago it was used, **Pinned**, the branch (a long one
is cut in the middle; hover the line for the whole name) and the agent when it
is not the one new sessions start with, and, at its right end, the session's pull
request and its state. A bold title means
something happened you have not seen.

**Session: Mark Done or Not Done** (on a row's menu too) marks a session done
once you have finished with it: its row is dimmed with a ✓ and moves after its
project's other sessions (pinned ones still lead). It is not archived and its
agent does not stop. When the session starts a new turn or waits on you again,
the mark goes by itself. The ✓ button beside the filter box, **Hide done
sessions** (**Session: Hide or Show Done Sessions**), leaves the sessions marked
done out of the list; a typed filter still finds them. Editora remembers the
switch.

The icon before the right edge is the session's pull request, shaped and coloured
by its state. Hover it to read *PR #12 · open · checks passing*; click it to show
the PR pane for that session. A session with no pull request shows none.

| Icon | Pull request |
| --- | --- |
| Arrow back into the base (green) | Open |
| Dots where the line will be (grey) | Draft |
| Line curving into the base (purple) | Merged |
| Cross (red) | Closed |
| Dashed outline (grey) | Not read in this window yet: show the session once to read it |
| Check badge on the icon | Ready to merge: done, and its worktree branch has commits its base branch does not have (a branch icon carries the badge when there is no pull request yet) |

The ADE reads only the shown session's pull request, so a session's icon is what the
forge said when you last looked at it in this window. A session has one pull
request, so no count follows the icon.

The dot at the right end says what the session is doing:

| Dot | State |
| --- | --- |
| Filled blue dot | Unread: a turn finished that you have not looked at |
| Grey ring | Working: a turn is running |
| ! in an amber dot | Waiting on you: the agent asked for permission, or looks stuck |
| × in a red dot | Failed: the last turn ended in an error |
| (none) | Idle, stopped, or done and seen |

Each state has its own shape, so you never need the colour to tell them apart,
and its tooltip and the row's spoken text name it. When the pointer is over a
row, **…** takes the dot's place: click it for the row's menu (the Menu key or
Shift+F10 open the same menu from the keyboard). When a session starts waiting on
you, the status bar says *“title” is waiting on you*.

**Session: Go to Next Waiting on You** (`Ctrl+Alt+W`) shows the next session
that waits on your answer, after the one selected. When you answer a session's
request and it asks nothing more, the next session waiting on you comes forward by
itself, and the status bar says where it went, with a **Turn off
auto-advance** link beside it. The same switch is in **Settings → AI Agent →
ADE sessions**. `Ctrl+1` to
`Ctrl+9` show the first to ninth session in the list as it is shown. Hold `Ctrl`
(`⌘` on a Mac) for a moment and each of the first nine rows shows its digit.

### Notifications

The ADE posts a desktop notification when a session it runs waits on you,
looks stuck, finishes its turn with a question for you, or fails. In
**Settings → AI Agent → ADE sessions** each kind has its own choice: **Never**,
**When I am not looking at it** (the default: the ADE window is not in front,
or shows another session; a session on either side of the split view counts as
shown) or **Always**. A session that looks stuck follows the choice for
sessions waiting on you. A finished turn is worth a notification only when the
agent's reply ends by asking you something (**When it asks me something and I
am not looking at it**); choose **Always** to hear about every finished turn.
Click a notification and the ADE comes to the front on that session. That works
on Linux with a `notify-send` that takes actions (libnotify 0.7.10 or later;
older ones and `gdbus` show the notification without the click) and on
Windows. On a Mac the click is not reported to Editora, so it does nothing.
A session an IDE window runs notifies from that window, as the AI Agent panel
always has.

### The tray icon

While the ADE window is open, Editora's icon sits in the system tray (the
notification area on Windows, the menu bar on a Mac, the panel on Linux). A blue
dot on it means an agent is working; an amber badge counts the sessions waiting
on you. Its tooltip says the same in words. Its menu lists the sessions that
wait on you (choose one and the ADE comes to the front on it), then **Show ADE**
and **Quit Editora**. Clicking the icon itself shows the ADE.

Turn on **Closing the ADE window keeps it in the tray** in **Settings → AI
Agent → ADE sessions**, and closing the window hides it behind the icon instead:
its sessions keep working, and notifications still come. Bring it back from
the icon, its menu, a notification, or by opening the ADE again. **Quit
Editora** in the icon's menu quits. Turn **Show an icon in the system tray** off
and the icon goes, and a hidden window comes back.

On Linux the icon needs a StatusNotifier host: KDE Plasma and most other
desktops have one; GNOME Shell needs the AppIndicator extension (Ubuntu has it
on). Where there is none, closing the window closes it, and the ADE's status
line says so.

To see whether your desktop shows the icon, click **Test** beside **Test the
tray icon** in the same settings: a test icon with a waiting badge shows for
ten seconds, and the row says whether it came, or why not.

#### Starting at login

Turn on **Start the ADE when you log in** in the same settings and the ADE
starts with your desktop session. Editora adds itself to your system's own
startup list (the autostart folder on Linux, a login item on a Mac, the
Startup apps on Windows), so you can also turn it off there, and the switch then
shows it off. With **Start it behind the tray icon** on (the default) the ADE
comes up behind its icon instead of opening its window; with the icon off, or
where none comes, it starts minimized. Only an installed Editora can start at
login: run from source, the switch is grayed.

`editora --minimized` does the same from a terminal: it starts the ADE behind
its tray icon.

### Since you left

Show a session again after it worked while another was shown, and one line
over its transcript says what happened meanwhile: how many turns ended, how
many files they changed, the newest turn's check (**Checked**, **Checks
failed** or **Not verified**), whether a turn still runs, and what waits on you
(an answer, a plan, a turn that looks stuck, a turn that failed). **×** closes
the line; it goes by itself once you start the next turn or show another
session.

### Opening and resuming

Selecting a session shows its transcript but never starts its agent. A session whose
agent is not running here is shown read-only from its transcript log, under a
line with its title and an **Open** button. **Open** (or Enter) resumes it,
which starts the agent's process again; so does sending it a prompt from the
composer under it, and the prompt is sent once the agent is back. The resumed
session starts with what its log showed. An agent that sends the old conversation
back as it resumes shows that instead. The model and mode chips under it show
what the session will start with; a pick there applies as it resumes. In a closed
session, a plan you were asked to approve shows as its plan card, saying how you
answered it, and a turn's footer chips open the files it changed.

Each session started in the ADE writes what its transcript shows to a log in your
Editora folder, `sessions/<id>.jsonl`, readable by you alone. API keys,
secret-named environment variables and well-known token formats are hidden
before anything is written. Deleting the session deletes its log. A session from
before Editora kept logs shows its title and **Open** only.

The pictures a session shows (a tool's screenshot, a picture you attached) are
kept once each beside its log, in `sessions/<id>.images`, readable by you
alone, so a closed session still shows them. Pictures are kept as they are:
nothing is hidden in them. A session keeps at most 200 MB of pictures; past
that its oldest go, and their place in the transcript says **not kept**.
Deleting the session deletes them.

### Pictures in the transcript

When a tool returns a picture, such as the screenshot the agent takes with the
Preview pane's browser tools, it shows as a thumbnail under the tool's row,
without opening the row. A picture you attach to a prompt shows on the prompt.
Click a thumbnail, or Tab to it and press Enter or Space, to open the picture
full size in a window of its own: it fits the window, **Copy Image** (`Ctrl+C`)
copies it, **Save As…** (`Ctrl+S`) saves it, and Esc closes it.
**Session: Open Latest Image** in the Command Palette opens the newest picture of
the session shown. The IDE's AI Agent panel shows the same thumbnails.

Images in the agent's replies still load only when they are inside the reply
itself: a picture at a web address, or a file the reply names, shows as its
alt text and address, and nothing is fetched.

### Finding in sessions

**Find in Transcript** (your keymap's find key, `Ctrl+F` or `⌘F`, anywhere in the
ADE window, the composer included; or **Session → Plan and Turn → Find in
Transcript…**) opens the find bar over the transcript shown, a closed session's too: Enter and
Shift+Enter step through the matches, and the entry that holds one is
scrolled into view and marked.

**Search Sessions** (your keymap's Find in Files key, `Ctrl+Shift+F` or `⇧⌘F`,
anywhere in the window; or **Session → Search Sessions…**) asks for words and finds them in
the log of every session, archived ones included, without starting an agent. The
places it found are listed with their session and the words around them; choosing
one shows that session with the find bar open on the words.

**Jump To…** (`Ctrl+K`, `⌘K` on a Mac, in the CUA keymap; in every keymap, its
Search Everywhere key: `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` in Emacs; or **View →
Jump To…**) is the quickest way to anywhere. One list holds your sessions, your
projects and the window's commands, best match first as you type: "login" finds
the session about the login form, "quit" finds Quit. Archived sessions come after
the others and say **Archived**. From three letters on it also looks through every
session's transcript, and the places it finds appear under the rest as they come in,
each with its session's title and the line around the words.

Jump To… also looks in the folder of the session you are looking at (its
worktree, or else its project). Under **File** it lists the files whose names
match what you typed, leaving out what the folder's `.gitignore` ignores; from
three letters on, under **Code**, it lists the lines of those files that hold the
words, each with its file name, line number and the words marked. Pressing Enter:

- on a session shows it;
- on a project starts a new session there;
- on a command runs it;
- on a file shows it in the **Files** pane;
- on a line of code shows its file in the **Files** pane at that line, with the
  words selected;
- on a place in a transcript shows that session, scrolled to the message, with the
  find bar open on the words there.

`Alt+Enter` (`⌥↩` on a Mac) on a file or a line of code adds it to your prompt
as an `@` mention instead, so you can point the agent at it.

Start the query with `>` for commands only, `#` for sessions, `@` for projects,
`"` for transcript text only, or `/` for the session's files and code only. Press the key again, or Esc, to close it. The
Command Palette's own key still lists the commands alone.

In the Emacs, IntelliJ, VS Code and Sublime keymaps `Ctrl+K` keeps its own job
(kill-line, Commit, or the start of a two-key chord), so there Jump To… is the
Search Everywhere key.

**Session → Next Session** and **Previous Session** (`Ctrl+Shift+]` and
`Ctrl+Shift+[`) move through the list.

### Chapters, views and export

**Chapters.** An agent can mark a new phase of its work (exploring,
building, testing) as a chapter: a divider in the transcript with its title
and time. Once a session has two chapters or more, its header has a
**Chapters** button that lists them; choose one to jump to it. A closed
session shows its chapters too.

**How much the transcript shows.** **Session → Plan and Turn** has three choices, **Transcript View Normal**,
**Transcript View Every Step** and **Transcript View Summary**,
remembered for each session; **Session: Next Transcript View** in the
palette goes from one to the next:

- **Normal**: each tool call is a folded row that opens on a click.
- **Every Step**: every tool call is open.
- **Summary**: each run of tool calls between two messages is folded into
  one line, **▸ N steps**. Click it, or press Enter or Space on it, to open
  the steps under it.

**Export.** **Session → Plan and Turn → Export Transcript…** saves the shown session's
transcript as a Markdown file where you choose: your prompts and the
replies, tool calls as folded blocks, plan and permission answers as one
line each, chapters as headings. **Session → Plan and Turn → Copy Transcript as Markdown**
puts the same text on the clipboard. Both work for a closed session
without starting its agent. They are made from the session's transcript
log, in which secrets were already hidden when it was written.

While any session works, Editora keeps the computer from going to sleep, so a
long turn is not cut short. To let it sleep, turn off **Keep the computer
awake while a session works** in **Settings → AI Agent → ADE sessions**.

### Idle sessions

A session's agent is a program running on your computer, and several of them use
a lot of memory. So when nobody has used a session for ten minutes — no turn
running, no permission card, plan or subagent waiting, no background command
running, and it is not on screen — Editora stops its agent. The session keeps its transcript and its place in the sidebar, and its
state does not change: an idle session is not a failed one. The transcript says
that the agent was stopped.

A command the agent runs in the background (Claude Code's background `Bash`,
such as a dev server or a long build) keeps going after its turn ends. While it
runs, the session shows as working in the sidebar and keeps its agent, since
stopping the agent would stop the command too. When the command ends, Claude
Code may start a turn of its own to tell you how it went: it shows as a running
turn, which you can stop, and the session shows as done when it ends.

Opening the session (**Open**, or Enter in the list) or sending it a prompt
resumes it. While it resumes, the agent's chip in the composer says
*resuming…* and so does the status bar; a prompt you sent is sent once the
agent is back.

Editora also keeps at most six agents running at once in an ADE window. When
another one starts, the session used longest ago that is idle and not on screen
gives up its agent first. A session that is working or waiting on you is never
stopped, so more than six can run while they are busy. The Editora Agent runs
inside Editora and does not count.

### What a session costs

Each session runs programs on your computer: its agent and the relay that gives
the agent Editora's tools, the language servers on its folder, the browser it
uses, apps it started and its terminals. To see what they use, choose
**Activity…** in the session header's **⋯** menu. The popover lists each of
them with its CPU and memory, and the session's total. A language server or
the browser that another session uses too is marked **shared**; it is not in
the session's own total, which says how much it shares besides.

**Release** stops the session's agent and closes its browser tab now, as an
[idle session](#idle-sessions) does after ten minutes. The transcript stays,
and the next prompt resumes it. It is grayed, with the reason in its tooltip,
while a turn runs, the session waits on you, or a background command runs.

**Session: Show Activity of All Sessions** (in **Jump To…**, and Session →
Agent) lists every session of the window by the memory
it uses, heaviest first, then the processes sessions share, each counted once.
Choose a session there to show it. Hover over a session in the sidebar to see
its total in the tooltip.

Editora measures only while one of these is open, every two seconds, as the
[Activity](/docs/activity) view does. The sidebar's tooltip takes one measurement
when it shows, and none while its figure is fresh.

### Two sessions side by side

**Session: Toggle Split View** opens a second side in the middle column,
beside the session you have open. Each side has its own transcript, its own end
box and its own composer, so you can watch one agent work while you answer the
other.

- A strip over each side names the session it shows. The focused side's
  strip has a filled dot and a heavier top edge; the other side's has a hollow
  dot. A screen reader hears *Left side (focused)* or *Right side* before the
  session's name.
- Clicking in a side, or moving the keyboard into it, focuses it.
- Selecting a session in the sidebar shows it on the focused side, and the side
  pane follows the focused side's session.
- A session shows on one side only: choosing the session the other side shows moves
  the focus there instead.
- Drag a session's row from the sidebar onto a side to show it there; the side
  under the pointer is outlined while you drag. With the split closed, drop it
  on the left or right half of the middle column: the split opens with the
  session on that half. `Esc` cancels a drag. Dragging never reorders the list or
  moves a session to another project.
- **Session: Open Beside** (on a row's menu too) does the same from the
  keyboard: it shows the selected session on the other side, opening the split
  when it is closed.
- `Alt+PgDn` and `Alt+PgUp` (`C-x o` and `C-x O` in Emacs) visit both sides.
- **Session: Toggle Split View** again closes the side that is not focused.
  When the focused side shows no session and the other does (you opened the
  split and closed it again), the side with the session stays.

Each side keeps room for its transcript and its whole composer, the round
button and the model and mode chips included: opening the split narrows the side pane, and
when that is not enough (as at the window's default size) hides it and says
so. Its stripe button shows it again. Closing the split gives the pane its
width back.

The ADE remembers the split, the sessions on each side and where the divider is,
and opens with them the next time. With the split closed, it opens with the
session you had open.

### Renaming, pinning, archiving, deleting

Right-click a session, or use the **Session** menu, which acts on the session selected
in the list:

| Action | Command | In the list |
| --- | --- | --- |
| Rename | **Session: Rename…** | F2 |
| Pin, or unpin | **Session: Pin or Unpin** | |
| Mark read, or unread to come back to it | **Session: Mark Read or Unread** | |
| Mark done, or not done: dimmed with a ✓, after the others | **Session: Mark Done or Not Done** | |
| Show it on the split view's other side | **Session: Open Beside** | |
| Archive: the agent stops and the session leaves the list | **Session: Archive** | Delete (`⌘⌫` on a Mac) |
| Bring an archived session back | **Session: Archive**, or **Bring back** on its menu | |
| Delete from the list, after asking | **Session: Delete…** | Delete (`⌘⌫` on a Mac) on an archived session |
| Start a [side session](#side-sessions) from it | **Session: New Side Session…** | |

A session's agent can name the session itself once its task is clear, and
the transcript says "Renamed to …". A name you gave it with Rename is never
changed by the agent.

Archiving offers **Undo** in the status bar. Deleting cannot be undone; the
agent's own session files stay where the agent keeps them. If the session has a
worktree, archiving or deleting it also asks about the worktree (see
[Removing a worktree](#removing-a-worktree)).

### Side sessions

A side session is a session started from another session, for a piece of work that
should run beside it: a test to port, a question to check, a fix to try in
its own branch. It is an ordinary session with its own agent and worktree. When
its turn ends, the session that started it (its parent) hears about it.

**Starting one.** Use **Session: New Side Session…** in the Session menu or
the palette, or **New Side Session…** on a session's row menu. The New session
dialog opens filled from the parent: its project, agent, model and mode, and
a new worktree cut from the parent's branch. A line names the parent. When
the parent's worktree has uncommitted files, a line says so: they stay
there, and the side session starts from the parent's last commit. For a
Claude Code parent, **Start with this session's conversation** (off by
default) starts the side session's agent with a copy of the parent's
conversation so far, then your first prompt; it runs in its own worktree, and
the parent's conversation is not changed. Its transcript says so. A session
that is archived, or that is itself a side session of a side session,
starts none, and the status bar says why.

**Started by the agent.** A session's agent can start side sessions too, with
Editora's `start_session` tool. The Editora Agent has it built in; other
agents get it with Editora's MCP tools. It asks you first: a card in its transcript,
**Start a side session “…”**, says where the side session will work and
shows the brief the agent wrote for it. **Start** starts it; **Start, and
allow for this session** starts it and lets this session's agent start more without
asking until the session's agent stops; **Not now** tells the agent no. A side
session an agent starts runs the parent's agent and model, in the parent's
mode or a less permissive one it asked for, never a more permissive one. It
is not opened for you: it appears under its parent in the sidebar. An agent
cannot start one when the session already has four side sessions working or
waiting on you, from a side session of a side session, or past the project's
worktree limit; the transcript says why. A Claude Code agent may ask for the
side session to start with this session's conversation (`context: "fork"`);
other agents cannot, and are told why. The agent can also send its side
sessions messages (marked as from the parent's agent, not from you), and list
them. A side session's agent can send its parent a message, which arrives as
a note. Only you answer a side session's permission cards, stop, archive,
delete or merge it.

**Proposed by the agent.** An agent can also propose a follow-up without
starting anything: a card in its transcript, **Proposed: …**, says where
the side session would work and shows the brief folded (**Show the whole
brief** opens it). **Start** starts it as if you chose New Side Session on
that session, with the brief as its first prompt and the proposal's title;
**Dismiss** drops it. Until you answer, the proposal is listed dim under its
session in the sidebar as **Proposed: …**; selecting the row shows the card,
and its menu has Start and Dismiss. A session has at most three proposals
open, and a proposal goes after seven days.

**In the sidebar**, side sessions are listed one step in under their
parent. The parent shows **⑂** and how many it has. Click its arrow, or
press Left and Right, to fold and unfold them. **Hide Side Sessions** and
**Show Side Sessions** on its menu do the same. A folded parent's dot shows
the family's most urgent state. A side session that waits on you always
shows in **Needs you**, as "Parent › Side session", even when its parent is
folded. A side session whose parent is archived is listed on its own, with
"from \<parent\>" on its second line.

**Where it started.** When a side session starts, by you or by the agent,
its parent's transcript gets a card at that point: the side session's
title, its state as it is now (working, needs you, done, failed, idle,
archived or deleted) and its branch, with **Open** and **Open Beside**. The
card follows the side session: its state changes while you watch, as in
the sidebar. It tells the parent's agent nothing and does not mark the
parent unread.

**The note.** When a side session's turn ends, or it waits on you, its
parent's transcript gets a note. The note shows its title and state, the
start of its last message, its branch, the lines it changed and the time it
came. **Open**
shows the side session. **Open Beside** shows it in the split view's other
side. **Review Changes** opens its changes in the Diff pane. A parent you are
not looking at is marked unread. A note that says the side session waits on
you is amber until the side session goes on; then it says **✓ Answered**.

**What the parent's agent hears.** The notes go to the parent's agent with
your next prompt to the parent, in front of it, marked as reports from side
sessions and not your words. A line in the transcript says how many went.
Each note goes once.

**The parent is woken.** When a side session's turn ends while its parent is
idle and none of the parent's other side sessions is still working, the ADE
starts a turn on the parent with the notes alone. The transcript says
"Started by 1 side session report, with no prompt from you". At most five
such turns run in a row; after that the notes wait for your next prompt to
the parent, and any prompt from you starts the count again. A parent whose
agent is not running in the ADE window waits for you too.

**Headers.** A parent's [header](#the-session-header) has a **Side
sessions** menu that says how many work, wait, are done or failed, and opens
any of them. A side session's header has a **⑂ Side session of …** link back
to its parent.

**Archiving and deleting.** Archiving a parent asks whether its side
sessions go too: **Archive All** or **Only This Session**. Side sessions still
working are named, and archived ones are stopped. Bringing the parent back
asks the same about the side sessions archived with it. Deleting a parent
deletes only the parent unless you tick **Also delete its side sessions**;
the side sessions kept become sessions of their own. Each worktree is offered
for removal as usual.

In the IDE's AI Agent panel, the **Chats** list stays flat: a side session's
second line says which session started it.

## Worktrees

On a project in a Git repository, a new session works in a **Git worktree of
its own** by default: a separate checkout of the repository, on a new branch,
so the agent's changes stay away from your working copy and from other sessions.

In the New session dialog:

- **Own worktree** is the switch. A project's first session has it on; after
  that it starts as the project's last session left it.
- **Branch name** follows the branch prefix, `agent/` unless you change it
  (**Settings → AI Agent → ADE sessions → Branch prefix of a new session’s
  worktree**; any Git branch prefix, or none). Leave it empty and the
  branch is named from the first prompt (`agent/fix-login`, then
  `agent/fix-login-2` if that is taken): its first words up to about 30
  letters, without a short word such as "the" or "in" at the end, and without
  the prompt's own `#word` markers. A prompt with no Latin letters, in Russian,
  Chinese or Hindi for example, is named by the date and a short code
  (`agent/2026-12-11-a3f0`). The line under the row says the name the branch
  will get before you press **Start**. A name you type that a branch already
  has is refused.
- **Base branch** (after **from**) is where the branch starts: a list of the
  project's branches, the one it has checked out first, as "main (checked
  out)". Leave that one to start from whatever branch the project has checked
  out when the session starts; pick another, or type a branch or a commit.

The worktree's folder is made **beside the repository**, named
`<repository>-agent-<name>`, the same place the IDE's
[worktree chats](/docs/ai#chats-in-worktrees-of-their-own) use. The session is
listed under its project, and its row shows the branch. The worktree is
trusted when the project is.

The worktree starts from the last commit. If your project has uncommitted
changes, the session's first line says how many it does not have and where they
stay.

If the worktree cannot be made (the base is not a branch or commit, the
repository has no commit yet, the name is taken, or Git fails), the status bar
says why, in red, and nothing starts until you choose **Start without a
worktree**, which starts the same session in the project folder.

Turn **Own worktree** off to have the agent work in the project folder itself.

A new branch prefix applies to new worktrees only. A session finds its own
worktree and branch through its record, so the ones it has keep working
whatever the prefix is now.

### Where a new session runs, in the composer

When you start a session with no first prompt (and no branch name typed),
where it runs stays open until you send one. A chip on the composer's row of chips, after **+**, says **Project folder**
or **New worktree from main**; its menu offers the two, then the project's
branches to cut the worktree from, the one checked out first. It starts as the
New session dialog left it. When you send the first prompt, a new worktree is
made then and named from that prompt; the session moves into it and the prompt
goes. If the worktree cannot be made, the prompt comes back to the composer and
the status bar offers **Start without a worktree**. The choice is remembered
per project, as the dialog's is.

The chip shows only before the first prompt, and only for a project in a Git
repository; after that, [Hand off](#handing-off) moves a session.
**Session: Where the Session Runs…** (in the Session menu under Branch) opens
the chip's menu from the keyboard.

### Setting up a new worktree

A fresh worktree has only what Git tracks: no `.env`, no `node_modules`, no
build output. A project can say what its worktrees need in a file it commits,
`.editora/worktree.json` in the project folder:

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** runs in each new worktree before the agent's first turn: one
  command or a list, through your shell (`bash`, or `cmd` on Windows). The first
  command that fails ends it.
- **`teardown`** runs in the worktree just before Editora removes it (when you
  archive or delete the session, or clean up worktrees). It is stopped after two
  minutes, and a failure never keeps the worktree.
- **`windows`** holds a `setup` or `teardown` used instead on Windows.
- **`copy`** lists globs of files to copy from your project folder into the new
  worktree when it does not have them: the files Git ignores, such as `.env`.
  `*` stays in a folder, `**` crosses folders; a glob that names a folder copies
  all of it. A file the worktree has is never overwritten, and links are not
  copied.
- **`ports`** is a range (or one port). Each session gets a port of its own from
  it, one no other session holds and nothing listens on, as the environment
  variable `EDITORA_PORT`: the agent and every command it runs see it, and so do
  the setup, the teardown and what you start from the session's Run pane. Tell
  your dev server to listen on it (`npm run dev -- --port $EDITORA_PORT`) and
  two sessions can run the app at once.

While setup runs, the session's transcript shows it as a step, its output is
in the [Run pane](#run) under **Running** (with **Log** and **Stop**), and the
first prompt waits. When it is done the prompt goes. If it fails, the
transcript says so with the exit code and where its output is, and the session
starts anyway. Setup is stopped after 30 minutes.

These are commands from the repository, run with your rights, so Editora uses
nothing in the file until:

- **the project is trusted**; if it is not, Editora asks first, as the session's
  agent would; and
- **you approved this very file.** The first time a project's worktree uses it,
  and again whenever the file changes, Editora shows the commands, the globs and
  the ports and asks once. **Run Setup** approves it; **Cancel** runs nothing,
  and the next new worktree asks again.

The file is always read from your project folder, never from the worktree, so
an agent cannot change what runs. Taking back a folder's trust forgets its
approval too.

### Removing a worktree

When you archive or delete a session that has a worktree, Editora checks what the
worktree holds and asks. **Cancel** is always the default.

- **Nothing to lose** (no uncommitted changes, no commits only on its branch):
  **Remove Worktree** removes the folder and its branch.
- **It holds work**: the question names the folder and branch and says what
  would go — uncommitted changes, commits no remote has, or both. **Delete
  Worktree** removes the folder and, with it, the uncommitted changes. A
  branch with commits of its own is always kept.

Either way, the question also names the worktree's ignored files (such as
`.env`), since they go with the folder.

Answer no and the worktree stays. Undo of an archive brings the session back, and
keeps the worktree if you undo before answering; a worktree removed by then
stays removed. Before it goes, Editora keeps the worktree's state, and opening
the session again makes the worktree again from it. If its branch had moved on
meanwhile, the worktree comes back where it was, on a detached HEAD, and the
status bar offers to check the branch out.

When the project folder is not trusted yet, the first session in a worktree asks
once whether to trust the project and its agent worktrees; the worktrees made
later ask nothing.

### Cleaning up worktrees

**Session → Worktrees → Clean Up Worktrees…** (**Session: Clean Up
Worktrees…** in the command palette) lists every agent worktree Editora made,
in every project: its session (or *no session*, when the session was deleted),
the session's state, the branch, when it last changed, its size on disk, and
what removing it would lose. The list fills in as each worktree is read; the
sizes come last. The line under the list adds them up.

- Worktrees whose session is archived or gone and that hold nothing to lose are
  ticked for you.
- A worktree that holds work (uncommitted changes, commits no remote has) is
  never ticked for you, and its last column says what would go. Tick it
  yourself and **Remove** asks once more, naming each.
- A pinned or running session's worktree, or one an IDE window is open on, is
  listed but cannot be ticked; hover its row to read why.

**Remove** takes the ticked worktrees one at a time, each the way archiving
removes one: its state is kept in a snapshot first, and a branch with commits
of its own is kept. A line under the list says which one is going. **Cancel**
during a removal stops after the worktree under way. Space ticks the selected
row from the keyboard.

### The session header

A line over the transcript says where the session works:

- **In a worktree**: the project, the base branch → the worktree's branch, and
  **+N −M**, the lines added and removed against the base, uncommitted changes
  included. The numbers follow the agent's edits, a moment after they settle.
- **In the project folder**: the project and its branch.

Click the branch to copy its name; the status bar says so. **Review** opens
[review mode](#review-mode) on the session's changes. The **Branch** menu holds
**Commit…**, the ways back, **Open PR…** (and **Fix Checks** while a check of
its pull request fails), Hand off, and **Open Worktree in IDE**, which opens
that folder in an IDE window. On a session in the project folder it holds
**Commit…**, Hand off and **Open Project in IDE**. When the session has a pull
request, its [banner](#pr) sits just
under this line.

After a squash or cherry-pick, the numbers count only what changed since: the
squashed work is in the base already. A command that cannot act right now is
grayed in the menus and the palette, and its tooltip says why. When the line
is narrow, as in the split view, the branch and the **Branch** menu stay; the
rest makes room, and **Review** moves into the menu.

#### The ship track

After the session's state, a worktree session shows how far its branch is on
its way to merged: **Working** · **Review** · **Committed** · **PR open** ·
**Merged**. The steps passed are tinted, the step it is at now is filled in,
the ones still to come are grey.

- **Working**: the agent is working, or has changed nothing yet.
- **Review**: files are changed, and some are not committed.
- **Committed**: every changed file is committed on the branch.
- **PR open**: the session's pull request is open.
- **Merged**: its pull request merged, or you merged the branch from the
  header.

Click **Review** or **Committed** to open review mode, **PR open** or
**Merged** to open the [PR pane](#pr). When the line is narrow, only the
current step stays. A session in the project folder has no track.

Before you commit, an amber **Outside the task** step can show between
**Review** and **Committed**, with a number. It lists the files the session
changed that look unrelated to what it was asked, each with why:

- **Risk list**: the path is in the project's `.github/risk-paths.txt`, if it
  has one (its `[group]` headers, globs and `!` lines).
- **CI, build or release config**: workflows, `pom.xml`, `build.gradle`,
  `package.json`, `Makefile`, a `Dockerfile` and the like.
- **Lockfile**: `package-lock.json`, `yarn.lock`, `Cargo.lock`, `go.sum` and
  the other package managers' locks.
- **Generated file**: minified files, source maps, generated code, and
  anything under `node_modules/` or a top-level `dist/`, `build/` or
  `target/`.
- **Formatting only**: the change is only whitespace, such as indentation,
  spacing or line breaks.
- **Not in the plan**: the session's plan names some of the changed files,
  but not this one.

Each file has **Undo File**, which puts it back as the base branch has it (with
**Undo** in the status bar), and **Keep**, which hides it for this session.
A file the session created can't be undone here; delete it if it does not
belong. The step only warns: **Commit** always works.

Next to it, an amber **Left behind** step shows when
the session's changes added TODO, FIXME, XXX, HACK or NOTE comments or
skipped tests (`@Disabled`, `@Ignore`, `it.skip(`, `pytest.skip(`, `t.Skip(`
and the like). It reads the branch's changes from Git, committed or not, so
it says the same after Editora restarts; lines the base branch already had do
not count. Click it for the list: a row opens the Diff pane's **Branch** view
at that change, and **Ask the Agent to Finish or Remove These** puts a prompt
with the list in the message box for you to read and send. The prompt asks
the agent to keep a NOTE comment that only explains something. It is only a
warning: you can still commit, and the **Commit…** question says the same
count. The step hides when there is nothing left behind. An agent can check the same list itself
with the `todo_scan` tool's `added_by_session` option.

#### More folders

A Claude Code CLI session can work in more folders than its own: a library
beside the app, a docs repository. Add them in **New session** (**Extra
folders → Add…**) or later with **Add Folder…** in the **Branch** menu or
**Session → Agent** (**Session: Add Folder…** in the palette); **Remove
Folder…** takes one away. Each folder is trusted first, asked as for the
session's own folder. The agent gets them as `--add-dir` when it starts: the
CLI cannot take one while it runs, so an idle session's agent starts again on
your next prompt, and a busy one after its turn. The project's tooltip in the
header lists them. Other agents have no way to take extra folders over ACP,
so the commands are grayed for them, saying so.

#### Tools and MCP servers

**Tools and MCP Servers…** (the **Branch** menu, **Session → Agent**, or
**Session: Tools and MCP Servers…**) opens a popover on the header: whether
the agent has Editora's own tools, then each MCP server the agent reports
with its state: connected, connecting, failed (the tooltip says why), needs
sign-in, or off. For Claude Code each has an **On** switch; the CLI keeps the
switch for this folder, so later sessions here start with it too. Other agents
do not report their servers over ACP, and the popover says so.

### Committing

**Commit…** (in the **Branch** menu, the **Session** menu and the Command
Palette) commits what the session changed, on its own branch: in its
worktree, or in the project folder for a session that works there. It takes
nothing back to the base and never pushes.

The question lists the changed files, each ticked: untick one to leave it
out of the commit. The commit message is filled in for you: the session's
title as its first line, then the start of the agent's last reply. Change it
as you like; under it, a count says how long the first line is and turns to a
warning past 72 characters, where Git and the forges cut it. If an IDE window
has unsaved changes to files in that folder, the question says so: the commit
takes what is on disk. If the session's changes added TODO, FIXME, XXX, HACK
or NOTE comments or skipped tests, the question says how many, as the ship track's
**Left behind** step does (in the project folder: the ones in what you are
committing). It is only a warning: **Commit** still works.

Commit runs the repository's hooks, as a commit in the IDE does. If a
pre-commit hook fails, nothing is committed and a window shows what the hook
said. Commit never amends a commit and never skips the hooks. It is grayed
while the agent works, and if a file changed while the question was up,
nothing is committed: look again and run it again. Afterwards the header's
**+N −M** and the [Diff pane](#diff) are read again. You can also commit from
[review mode](#review-mode), with the message you wrote there.

### Review mode

**Review** in the session header (or **Session: Review Changes**, a turn
summary's **Review**, or **Open review** in the Diff pane) lays the whole
review over the middle of the window. The side pane closes meanwhile; the
sessions list stays. Press **Esc**, click **Back**, or run Review again to go
back to the transcript, with the side pane as it was.

![Review mode: the changed files at the left, the diff with a comment under its line, and the summary, the commit message and Commit, Push and Open PR at the right](/screenshots/docs/ade-review-mode.png "Review mode on a worktree session.")

- **At the top**, what to compare: the branch, the uncommitted changes, the
  agent's changes not kept yet, or one turn, as in the [Diff pane](#diff). A
  commit opened from the [PR pane](#pr) shows what that commit changed, named
  at the top. It is only for reading: Keep, Undo, Mark as Reviewed and comments
  are not offered. Pick a scope at the top to leave it.
- **At the left**, the changed files, each with `+` (new), `−` (deleted) or
  `●` (changed), its `+N −M` and a tick once reviewed. Type in the filter to
  find one; click one to show it in the diff.
- **In the middle**, the diff, with line numbers. Keep, Undo, Mark as Reviewed
  and their keys are the Diff pane's. To comment on a line, double-click it,
  or press `C` (or **Comment** on a hunk) for the hunk's first changed line;
  write the comment and press **Comment** (`Ctrl+Enter`, `⌘↩` on macOS). It is
  a review comment, as in the IDE, and shows under its line.
- **At the right**, what the agent said it did, then:
  - **Send N comments to the agent**: every open comment on the session's
    files, as one prompt.
  - **Mark all reviewed**: every file listed.
  - **Commit message**: written for you from the session's title and the
    agent's last answer. Edit it as you like; **Draft again** writes it again.
  - **Commit…**, **Push…** and **Open PR…**: the same as in the **Branch**
    menu, each asking first. They are grayed while the agent works, and Open
    PR once the session has a pull request; the reason shows under them.

### Taking the work back

On a session in a worktree, the **Branch** menu (and the **Session** commands of
the same names) brings the work back to the base branch:

- **Merge into Base…** adds a merge commit, or one **squashed** commit. The
  question offers both and picks the one you chose last for the project.
- **Cherry-pick onto Base…** copies the branch's commits onto the base one by
  one, keeping their authors.
- **Push Branch…** pushes the branch to its remote, setting its upstream the
  first time, as the IDE's push does.

A session in its project folder has no worktree branch to merge or
cherry-pick, but its **Branch** menu and review mode still offer **Commit…**
and **Push…**: Push pushes the branch the project folder has checked out (for
example one the agent made), the same way, and says so when the folder is on
no branch. **Open PR…** works there too.

Each one asks first, and the question lists the commits, the files that
change, and where the base branch is checked out: nowhere, in a clean folder,
or in a folder with uncommitted changes to other files, which stay as they
are. Uncommitted changes in the worktree are committed on its branch first;
the question says so, and **Push Branch…** names them. Their commit message is
a field in the question, filled in with the session's title: change it there.
A squash's commit starts with the same message (with a merge commit and
nothing uncommitted, the field waits until you pick the squash). None of these runs
while the agent's turn runs, and if the worktree changes while the question is
up, nothing lands: look again and run it again.

Nothing is ever left half merged. If the merge or a commit would conflict, or
the folder where the base is checked out has uncommitted changes to the same
files, Editora says why and changes nothing: merge the base into the branch
first (or ask the agent to), or commit those changes there.

After a merge, the header says **Merged into** the base, and the status bar
offers **Archive and remove worktree…**.

### Handing off

A session can move between the project folder and a worktree, both ways, and go
on there with the same conversation:

- **Hand Off to Worktree…**, on a session in the project folder, makes a
  worktree and takes the project's uncommitted changes with it. The project
  folder is left clean.
- **Hand Off to Project Folder…**, on a session in a worktree, brings the
  worktree's commits and changes back to the project folder as uncommitted
  changes, for you to review and commit. The project folder must be clean, and
  the changes must not conflict with it; otherwise nothing moves and the
  status bar says why. The worktree stays until you remove it.

A session moves only between turns, and only when no IDE window has unsaved files
in the folder it leaves. A session with an agent other than the Editora Agent can
move only before its first prompt: such agents keep their session in the folder
they started in.

## The composer

The prompt box under the transcript is one rounded card. In it, from the top:
what you attached, as chips; the field ("Ask the agent, or type @ for a
file…"); then a row of chips:

- **+** opens a small menu: **Attach files…**, **Attach image…** and
  **Mention a file** (which types `@` for you).
- Before the first prompt, where the session runs (see
  [Where a new session runs, in the composer](#where-a-new-session-runs-in-the-composer)).
- The session's agent. A session keeps its agent; start a new session for
  another.
- The model and the mode, each a menu (see
  [Mode and model](#mode-and-model)), and the effort when the agent offers
  levels (**Effort: High**).

On the right of the row are the context ring (see
[Context and usage](#context-and-usage)) and one round button:

| The button | When | Does |
| --- | --- | --- |
| ↑ **Send** | no turn runs | Sends the prompt (Enter) |
| ■ **Stop** | a turn runs and the field is empty | Stops the turn (Esc); queued prompts wait |
| **Queue** (↑ with a small stack) | a turn runs and you have typed something | Queues the prompt (Enter); in a Claude Code session set to send during the turn, it is **Send** and sends into the turn |

Hover the field for its keys:

| Key | Does |
| --- | --- |
| Enter | Send the prompt (**Send**); while a turn runs, queue it (or, in a Claude Code session, send it into the turn: see [The queue](#the-queue)) |
| Shift+Enter | A new line |
| Esc | Stop the running turn (**Stop**); queued prompts wait |
| `@` | Mention a file, a symbol or the Git changes |
| `/` | Editora's own commands, then the agent's |
| ↑ / ↓ | Your earlier prompts in this session (in an empty field) |

`Ctrl+Shift+J` (**Session → Go to the Prompt**) puts the focus in the composer from
anywhere in the window. When the session runs in an IDE window, the composer says
so, and what you send goes to that window's agent.

The prompt box grows with what you write, up to about 40 % of the column; a
longer prompt scrolls inside it.

When the row of chips is short, for example with a side pane open or in a
split view side, the agent's chip is hidden; the session's row in the sidebar
still names its agent. **+**, the model and mode chips and the round button
stay whole.

### Mentions, attachments and commands

As in the IDE's agent panel:

- Type `@` to mention one of the session folder's files or symbols, or its Git
  changes; the agent gets what you mention with the prompt. The first `@` in a
  folder reads it, so a large folder takes a moment; meanwhile the list says
  **Finding files in** the folder. A session with no folder has nothing to
  mention: the list says so, and you attach files instead.
- Choose **+ → Attach files…** or **+ → Attach image…**, paste files or a
  picture (a screenshot), or drop files or a picture from a web browser on the
  field to attach them. A picture shows as a thumbnail over the field (click it
  to see it whole), any other file as a chip; × or Backspace in an empty field
  takes the last one off. The prompt in the transcript says what went with it,
  and shows an attached picture as a thumbnail.
- Type `/` for Editora's own commands first: `/new` (a new session), `/side`
  (a side session from this one), `/model`, `/mode`, `/review` and `/undo`
  (the last turn's changes), `/rewind` (to an earlier prompt) and `/copy` (the
  last answer). The agent's own commands follow (Claude Code's `/compact`,
  say). Until the agent has started and offered them, the list's last row says
  so.
- ↑ in an empty field brings back your earlier prompts in this session.

### The queue

Type while the agent works and the round button turns to **Queue**: press it
or Enter and the prompt waits in a queue over the card, one compact row each
(the prompt cut to one line; hover it for all of it). It goes when the turn
ends, one at a time, in order. Each queued prompt has
**Send now** (stop the turn and send this one first), **Edit** (back into the
field) and **Remove**.

**Send during turn.** In a Claude Code session, a queued prompt also has
**Send during turn** while a turn runs. The prompt goes to the agent at once,
without stopping it: the agent takes it in at its next step (after the tool it
is running, say) and the turn goes on with it. The transcript shows it as your
prompt, marked **Sent during the turn**, and the agent's reply follows it. What
you attached or mentioned goes with it, as with any prompt. If the turn ends
before the agent takes it, the prompt goes back to the front of the queue and is
sent as the next turn. A prompt sent during a turn is part of that turn: rewind
to the turn's own prompt to take it back. From the keyboard, **Session: Send
First Queued Prompt During the Turn** in the command palette does the same for
the first queued prompt.

To make Enter do this for every prompt you send while a turn runs, set
**Settings → AI Agent → ADE sessions → While a turn runs, Enter** to **Sends it during the
turn** (the default is **Queues the prompt**). Other agents have no way to take
a prompt during a turn: their queued prompts have no **Send during turn**,
**Send now**'s tooltip says why, and Enter always queues.

**Stop** (the round button with the field empty, or Esc) pauses the queue: the turn ends, the queued prompts stay,
and **Queue paused** shows over them; nothing is sent. A turn that fails pauses
the queue too, since what you queued may rest on it. To go on, press **Send
now** on a prompt, which sends it and then the rest, or send a new prompt from
the field, which goes first and the queue follows. **Edit** and **Remove** work
while it is paused.

If the agent stopped, the queue waits for you: **Send now** puts the prompt
back in the field and starts the agent again, and Enter sends it.

The queue is kept with the session. Close the ADE (or Editora) with prompts
queued and they are back when you open the session again, paused under
**Queue paused**: nothing goes by itself after a restart. The prompts you sent
are kept too, so **Up** in an empty field still recalls them.

### Compaction and Decisions

When the agent's context fills up, the agent *compacts* it: it sums up the
conversation so far and goes on from the summary. The transcript shows where
that happened with a divider: **Context compacted** (or **Context compacted
with /compact** when you asked for it), with how many tokens the context held
before and when. Claude Code and the Editora Agent both report it.

A summary can lose what you decided. So the session keeps a short
**Decisions** list of its own:

- the answers you gave to the agent's questions,
- the plans you approved or sent back,
- the tools you allowed for good (**Always allow**) or refused,
- and any of your own messages you pin: hover over a prompt of yours and press
  the pin button in the row under it (or right-click it and choose
  **Pin to Decisions**).

After a compaction, the next prompt you send carries the list to the agent
once, before your words, and a line under your prompt says so. The prompt
after that goes alone. The list keeps its newest decisions within 2,000
characters; a long message is cut when pinned. It is kept with the session,
so it survives closing the ADE too.

The [Plan](#plan) pane shows the list under the plan, with what each decision
was; **×** takes one out.

### Context and usage

Beside the round button, a small ring fills as the session uses the agent's
context window, amber from 80 % and red from 95 %; its tooltip has the share,
the tokens and what the session cost, when the agent says.

Click the ring, or run **Session: Show Context Usage** (Session → Agent), to
see what fills the window. With Claude Code you get a bar and a row per part,
as its `/context` command lists them: the system prompt, system tools, MCP
tools, memory files, skills, the messages, the buffer kept free for compacting
and the free space, each with its tokens and its share. A new session shows
them before your first prompt, and they are read again after each turn. Other
agents report only the total. Press Esc or click elsewhere to close it.

### Claude usage limits

With Claude Code, the foot of the sidebar shows how much of your Claude plan
is used, as Claude Code Desktop does: the **5-hour limit** (*5 h*) and the
**weekly limit** (*Week*), each as a share. These are Claude's limits, not the
ADE's sessions. Click it, or press Enter on it, for a row per limit with its
bar and when it resets, the time the figures were read, and whether extra
usage is on.

Past a warning threshold the figures turn amber and, in a Claude Code session,
a line over the composer says how much of which limit is used and when it
resets ("Claude plan: 91% of the weekly limit used"); at the limit they turn
red and the line says the limit is reached ("Claude plan: 5-hour limit
reached"). Sessions of other agents show no such line: the limits are Claude's.

The figures come with Claude Code's own answers, so Editora asks nothing more
of your account for them. They show once a Claude Code session or AI action has
answered since Editora started, and other agents add nothing to them.

### Mode and model

On the composer's row of chips, two chips show the session's **model** and **mode**. The mode
says how far the agent may go without asking: for Claude Code, **Ask** asks
before each change and command, **Edit** changes files without asking,
**Plan** only looks and plans, and **Auto** decides each permission itself.
Other agents list their own modes and models. Click a chip, or Tab to it and
press Space, to pick another; the chip follows when the agent switches by
itself (after you approve a plan, say).

- **Choose Mode** (`Ctrl+Alt+.`, `⌥⌘.` on a Mac) and **Choose Model** open the
  same choices in a picker; **Next Mode** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) moves to
  the next mode, as Shift+Tab does in Claude Code. They are in **Session →
  Agent**. Shift+Tab itself still moves the focus back.
- A mode that skips approval prompts (Auto, bypass) shows amber with ⚠: the
  agent acts without asking you.
- When the agent offers a reasoning level, a third chip, **effort** (it reads
  **Effort: High**, say), picks it.
  For Claude Code it lists the levels the session's model supports (**Low**,
  **Medium**, **High**, **Extra high**, **Max**), after **Default**, Claude
  Code's own level for the model. A pick takes effect from the agent's next
  request, and the session keeps it: when you reopen it, Claude Code starts in
  the same level.
- A mode or model the agent uses but does not list is shown as the agent's own.
- Each session keeps its own mode and model, in both sides of the split view,
  and after you quit and start Editora again.
- A session whose agent is resting ([idle](#idle-sessions)) still offers what
  its agent last offered; your pick applies when the agent comes back, before
  your next prompt reaches it.
- When there is nothing to pick (the agent offers no modes, or it has not run
  yet and Editora knows nothing of it), the chip is grayed and its tooltip says
  why.

In the transcript, Page Up and Page Down scroll, and `Ctrl+Home` and
`Ctrl+End` (`⌘` on a Mac) go to the start and the end. Scrolling up stops the
transcript following new text; going back to the end, or sending a prompt,
starts it again. While you read further up and more arrives, **↓ Latest**
shows at the bottom right; it turns amber, **↓ Waiting on you**, when a
permission or a plan waits for you, and the view stays where you are reading.
Click it, or press Enter on it, to go to the end. A very long session keeps its
newest turns in view; its first line then says the earlier ones are not shown,
and **Search Sessions** finds them in the log.

#### Turns

Each turn of a session reads as four parts, in a column about as wide as a
page:

1. **Your prompt**, as a bubble on the right.
2. **What the agent did**, as one line. While the turn runs, the line under
   the transcript says what the agent is doing now, how long the turn has run
   and how many steps it took (*Editing README.md · 0:07 · 3 steps*), or
   *Waiting on you* while a permission or a plan waits for your answer. Once
   the turn ends, the line says what it did, for example *Worked 41 s · read 3
   files · ran `mvn test` · edited 1 file*. Click the line, or Tab to it and
   press Enter or Space, to see the agent's tool calls, thoughts and subagents
   under it; do it again to fold them.
3. **The agent's answer.**
4. **A footer**: a chip for each file the turn changed, with the lines added
   and removed, then **Review**, **Undo**, whether the change was checked (see
   [Checked or not verified](#checked-or-not-verified)), how long the turn
   took, and a copy button for the answer. Click a chip to see that file's
   change from this turn in the [Diff](#diff) pane.

When one of the agent's steps failed, the line shows ✗ and says so, and the
steps stay open at the one that failed. To see every turn's steps open, while
it runs and after, turn on **Always expand the agent's work** in **Settings →
AI Agent → ADE sessions**. **Transcript View Every Step** shows them all open
too.

A long prompt (past 15 lines or 2,000 characters) shows its first lines, with
**Show the whole prompt** under it, and **Fold the prompt** folds it again.

A file's link in the transcript (in a tool's card or a reply) shows that file
in the [Diff](#diff) pane when the agent changed it and you have not reviewed
it yet; any other file opens in an IDE window. Shift+click, or Shift+Enter,
always opens it in an IDE window. A turn that changed many files shows the
first eight chips in its footer, then **+N more**, which shows the rest.

Code in the transcript is in your editor theme's syntax colours: the lines a
Write or Edit card shows (in the file's language, removed lines too, each still
marked `+` or `-`), a code block in a reply (by its language tag; one without a
tag only when it is plainly JSON, XML or HTML), and a tool's output when it is
JSON, XML or HTML. Anything else stays plain, and so does a very long block
until it is complete.

Point at a prompt or a reply (or Tab to it) to show the row under it: when it
was sent (point at the time for the full date), **Copy**, and on a prompt
**Copy to the composer** (puts its text in the composer, after what you have
written) and **↶** (see [Rewinding to a prompt](#rewinding-to-a-prompt)). A
session opened again keeps its times; one its agent played again shows them for
the prompts it can match.

While a turn runs, the agent's current task list is pinned over the transcript
(*Tasks · 2 of 4*), and it folds to one line when the turn ends.

When the agent has a plan for you to approve, the transcript shows it on one
**plan card**: the plan itself (the first 20 lines, cut where a paragraph, a
list item or a code block ends, with **Show the whole plan** for a longer one
and **Fold the plan** to fold it again), then **Implement**, **Approve only**, **Reject**
and **Open plan**. An agent that asks in its own words, as Claude Code does,
has those answers under **More**. A plan written in plan mode is the reply
just above the card. Once you answer, the buttons go and the card says what
became of the plan (*the agent carries it out*, *your next prompt starts the
work*, *Plan rejected*); the plan stays there to read again. The plan waits until you
answer it, even while you look at another session, and the agent is not stopped
meanwhile. Choosing another mode in the composer also counts as an answer. Each turn that changed files ends with a summary: **Keep
All** marks every file as reviewed, **Review** opens the [Diff](#diff) pane on
that turn, **Undo** puts the turn's files back (after asking, and naming later
turns that changed the same files: an open file gets one undoable edit, a
closed file is written to disk with a Local History copy kept first), and
**Save All** saves the files an IDE
window has open with unsaved changes.

#### Checked or not verified

A turn that changed code says on its footer whether the agent checked the
change after its last edit:

- **✓ Checked**: a build, test, diagnostics or browser check ran after the
  last edit and passed.
- **✗ Checks failed**: the last such check failed.
- **○ Not verified**: the code changed and no check ran after it.

A turn that changed nothing, or only documentation (Markdown, text, a README),
shows no chip. Editora reads the turn's own tool calls: commands such as
`mvn test`, `npm test`, `pytest`, `go test`, `cargo test`, `gradle test` or
`make test`, and Editora's **test_results**, **get_diagnostics** and browser
tools. Point at the chip to see which check it rests on.

When the agent's answer says the work is done (*tests pass*, *fixed*, *done*)
but the chip says **Checks failed** or **Not verified**, the chip turns to the
accent colour and the recap offers **Ask the Agent to verify**. It puts a
message in the composer asking the agent to run its checks, or to look at the
one that failed. Nothing is sent until you send it, and nothing waits on it:
the chip only tells you. The command **Session: Ask the Agent to Verify** in
the Command Palette does the same.

### Rewinding to a prompt

Point at one of your prompts in the transcript and press the **↶** button on
the row under it, or right-click it and choose **Rewind to Here…**, to undo what the agent did from
that prompt on. From the keyboard, press the Menu key or Shift+F10 in the
transcript: it opens that menu for the newest prompt on screen, or for the card
you moved to with `Alt+↑` and `Alt+↓`. **Session → Plan and Turn → Rewind…** does the same for any
prompt: it lists the prompts you can still rewind, newest first, for you to
pick one.

- The files that prompt's turn and every later turn changed go back to how
  they were before that turn. Files the agent did not change are not touched.
- First a question lists every file, named from the session's folder, and what
  happens to it. Nothing changes until you choose **Rewind and Edit**.
- A file you edited after the agent left it goes back to its Local History
  copy from before that turn, and the question says your edits since are
  replaced. A file the agent created is left for you to delete.
- An open file is put back as one edit you can undo. A closed file gets a
  Local History copy first.
- In a Git repository, Editora also takes a snapshot of the session's files as
  each turn starts. A file the agent changed without Editora seeing it (with a
  shell command such as `sed -i` or `npm install`, or an agent that writes files
  itself) goes back to that snapshot, and a file it made in those turns is
  removed. Ignored files (those in `.gitignore`) are not in the snapshots and
  are left as they are. The snapshots never touch your branch, your staged
  changes or your stash, and they are deleted when you archive or delete the
  session. No snapshots are taken when the repository is your home folder (a
  dotfiles repository), a folder above it, or the root of the disk: a snapshot
  there would copy your whole home folder into Git at every turn.
- The rewound prompts are marked **↶ Rewound**, and the first one goes back
  into the composer, so you can edit it and send it again.
- If some files could not be put back (one you typed into meanwhile), the
  transcript says which, and the prompts are not marked: run **Rewind to
  Here…** again for the rest.

**In a Claude Code session**, the question offers two answers:

- **Files and Conversation** (the default) puts the files back and takes the
  agent back too: it forgets those turns, as if they had not run. The
  transcript says **The agent's conversation was rewound too**. A session whose
  agent was let go while idle is rewound as it resumes.
- **Files Only** puts the files back and leaves the agent remembering the turns,
  as with other agents.

**With other agents** (and with **Files Only**), the agent does not forget those
turns: those agents have no way to take them back. Your next prompt tells it
which files were put back, and that note shows under the prompt. While a turn runs, **↶** is grayed and its tooltip says why: stop
the turn first, or let it end. A prompt that ran before the session was opened in
this window (one its log or its agent shows again) has no **↶**: Editora has
no record of what it changed.

### Editing a prompt and running it again

**Edit and rerun…** on a prompt's row (or its right-click menu) does a rewind
and a new prompt in one step. The prompt's card turns into an editor holding
its text. Change it and press **Enter** (**Shift+Enter** starts a new line,
**Esc** puts the card back). Nothing is rewound until you press Enter.

- The files go back as **Rewind to Here…** puts them back. When some file
  would change, the same list of files is shown first; when none would, no
  question is asked.
- In a Claude Code session the agent's conversation goes back too: there is no
  choice to make, since rerunning a prompt means its turn never happened. With
  other agents, the edited prompt carries the note that says what was put
  back, and the line under the editor says so.
- If the files cannot go back, or you answer no, your edited text waits in
  the composer, unsent.

### Forking a session from a turn

**Fork from here** on a prompt's row (or **Fork from Here** in its right-click
menu) starts a new session as this one was when that turn ended. It is offered
once the turn has ended.

- In a Git repository the new session gets a worktree of its own, cut from the
  branch this session works on. Its files are made what they were at the end of
  that turn (from the turn's snapshot), shown as uncommitted changes. Changes
  made since, here or by later turns, are not in the fork. Without a snapshot of
  that turn, the worktree has its branch's last commit, and the transcript says
  so. Outside a Git repository the fork works in the same folder.
- In a Claude Code session the new session's agent starts with this session's
  conversation up to the end of that turn, as its own. Other agents cannot
  copy a conversation: the earlier prompts and replies (their last 6,000
  characters) go with your first prompt as a note, and the transcript says so.
- The fork waits for your first prompt, with the same agent, model and mode.

### The recap's buttons

When a turn ends, its footer ends the transcript. Over the footer of the last
turn, a recap says what the footer does not: that the turn failed, how many of
its tasks are done, and how you answered its plan. The next prompt takes the
recap away; each turn keeps its footer.

Every button on the plan card and the footer is also a command in the
Command Palette and the **Session** menu: **Implement the Plan**, **Approve the
Plan Only**, **Reject the Plan…**, **Open the Plan**, **Review the Last
Turn**, **Undo the Last Turn…** and **Retry the Failed Turn**. The palette also
has **Run Recap Action 1** and **Run Recap Action 2**, the recap's first
and second buttons (the last turn's **Review** and **Undo** when the agent
offers none of its own). **Implement the
Plan** (`Ctrl+Alt+Shift+I`) and **Reject the Plan…** (`Ctrl+Alt+Shift+X`) have
keys; the others have none of their own, and you can give them some in your
[keymap](/docs/keymaps). While a
card is not shown, its commands are grayed and say why.

An agent can offer a question and up to two buttons of its own instead. It
does this by ending its reply with a comment the transcript does not show:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Point at a button to see what it sends or opens. A **reply** button whose
text is its label sends it as your next prompt. One whose text says more than
its label puts the text in the composer instead, for you to read it and press
Enter. A **command** button shows one of the side panes: Diff
(`tool.adeDiff`), PR (`tool.adePr`), Run (`tool.adeRunTest`), Plan, Terminal,
Files or Problems. Or it opens one of these, exactly as its menu entry does:

| Command | Button | What it opens |
| --- | --- | --- |
| `ade.commit` | Commit… | The [Commit](#committing) question |
| `ade.openPr` | Open PR… | The [Open PR](#pr) question |
| `ade.session.merge` | Merge into Base… | The [Merge into Base](#taking-the-work-back) question |
| `ade.pr.fixChecks` | Fix Checks | A prompt about the failing checks, in the composer, not sent |
| `ade.archiveSession` | Archive Session | Archive, with Undo in the status bar |
| `ade.newSideSession` | New Side Session… | The [New Side Session](#side-sessions) dialog |

Each of these asks you before anything changes, and the button shows
Editora's own name for it, whatever the agent called it. One that cannot act
now (the agent is still working, the session has no pull request or no
worktree) is grayed, and pointing at it says why. For example, an agent that
finished a fix might end with:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

The box shows any other command as plain text and never runs it: Push,
Cherry-pick and Delete are never buttons. Agents in the ADE that use
Editora's tools are told about these buttons. For other agents, ask for them
in the project's `AGENTS.md` or `CLAUDE.md`.

## Subagents

Some agents hand parts of a task to subagents (Claude Code's `Agent` tool, for
example), one or several at once, sometimes in the background. Each one is a
card in the transcript where the agent started it, folded:

- Its head says **Agent**, the subagent's name and what it does (left out when
  the name already begins with it), how many steps it took and how long it
  worked. The time it spent waiting for your answer is not counted.
- While it runs, the line under the head shows its latest step, and **Stop**
  stops that subagent alone (when the agent lets you); a screen reader hears
  *Stop subagent* and its name.
- Once it ends, the line shows the start of its report, the answer the agent
  got back.

Click the head, or press **Enter** or **Space** on it, to open the card;
**Right** opens it and **Left** folds it. Open, it lists the subagent's own
steps under it, indented, and one folded **Messages** row with what it wrote,
shown as formatted text. Once it ends, the open card ends with its **Report**,
long ones folded, and **Copy** on the card copies the report.
In the transcript, move the keyboard to a card with `Alt+↑` and `Alt+↓`, then
use the same keys. A subagent's steps never show as the agent's own.

The IDE window's agent panel shows the same card, folded only, with **Show
steps in the ADE**, which opens the ADE.

## Approvals

When the agent wants to run a command, change a file or use a tool that needs
permission, the session shows **!** and the request docks on top of the
composer, in amber, until you answer: *Allow `mvn test`?*, with **Allow once**,
**Allow…** and **Reject**. When one of the agent's subagents asks (Claude
Code's `Agent` tool, for example), the line under it names the subagent:
*Subagent “Check the tests”*. With several waiting, the dock shows the oldest
and says *1 of 3 waiting*; ↑ and ↓ (or the dock's small arrows) step between
them. Pick how long the answer lasts:

- **Allow once** (or Enter in the empty composer): this request only.
- **Allow… → Allow for this session**: until this session's agent stops (its agent
  exits, you archive the session, or you close the window). Other sessions still ask.
- **Allow… → Always allow in this project**: for every session in this project, in the ADE
  and in IDE windows alike.

For a command, a remembered answer covers the program and its subcommand
(allowing `git status` does not allow `git push`); the **Allow…** menu says
what it covers. **Reject**, or Esc on the dock, denies this once. To reject
with a reason, type it in the composer while the request is docked and press
Enter: the request is denied and what you wrote goes to the agent as your next
prompt. Where the request was asked, the transcript keeps one line that says
what was asked, how you answered and when (*✓ Allowed `mvn test` once ·
14:02*). The rules are the same as in the IDE, whose AI Agent panel shows the
request as a card: see the [AI Agent](/docs/ai#ai-agent) page.

**Agent: Allow** (`Ctrl+Alt+Y`), **Agent: Allow for This Session**
(`Ctrl+Alt+Shift+Y`) and **Agent: Reject** (`Ctrl+Alt+X`) answer the open
session's oldest waiting request, in the ADE and in an IDE window alike. A request
answered in one window shows as answered in the other.

To take an "Always" answer back, open **Settings → AI Agent → Always-allowed
requests** (from an IDE window) and **Remove** it; the agent asks again.

### Outward actions

Some commands reach beyond your machine: pushing a branch, opening or merging
a pull request, creating a release, publishing a package, deploying, sending
mail. In the ADE these always ask first, **in every mode, Auto included**,
and even when an earlier answer would have allowed the command. The request
docks as usual, with a line under it that says what kind of action it is:
*↗ Outward action: pushes to other branches*. Its **Allow…** menu offers
**Always allow pushes to other branches in this project** (or the class the
command is in) instead of "for this session"; **Settings → AI Agent →
Always-allowed requests** lists it, and **Remove** takes it back.

Pushing the session's own branch (its worktree's, as in
`git push -u origin HEAD`) does not ask. A push to any other branch does, and so does
`git push origin HEAD:main`, a forced push, a tag, or any push from a session
that works in the project folder rather than in its own worktree.

Editora reads each command line, chained commands included, but not what a
script or alias runs. Claude Code, the Editora Agent and agents that ask
before their commands are held at the card. An agent that runs its commands
without asking is not stopped: the turn shows a line instead, *↗ Outward
action ran without asking (pull requests, issues and releases): gh release
create v1.0.0*.

### Questions from the agent

Claude Code sometimes asks you to choose before it goes on: which approach to
take, which files to cover. Its questions dock on top of the composer (in the
IDE's AI Agent panel they are a card), and the session waits on you just as it does for
a permission: **!** in the sidebar, **Needs you**, a notification, **Go to Next
Waiting** and **↓ Waiting on you** all count it.

The card holds one to four questions, each under a short header. Pick one
answer, or as many as you like where the card says **Pick any number**; or
pick **Other** and type your own. When the agent sent a preview with its
options, the preview of the option you are on shows under them.

- ↑ and ↓ move from option to option, Space picks or ticks the one you are on,
  and Enter picks it and goes on to the next question, or answers once every
  question has an answer. **Answer** does the same with the mouse.
- Esc, **Decline** or **Agent: Reject** tells the agent you will not answer;
  it goes on without the answers. **Agent: Allow** never answers a question.
- Enter in the empty composer, or `Alt+↑` and `Alt+↓` in the transcript, put
  you on the first option. Text typed in the composer and sent declines the
  questions and goes to the agent as your reply.
- A long set of questions makes the dock taller, up to about 40% of the
  transcript, and scrolls inside it.

Where the agent asked, the transcript keeps one line with what you chose,
*✓ Answered: Color: Blue · Tests: Unit, FX*. A closed session shows it the
same way.

### When the agent looks stuck

An agent sometimes goes round in circles: it runs the same command again and
again, or reads and searches without getting anywhere. The ADE watches every
agent's tool calls while a turn runs, and the session **looks stuck** when the
agent makes:

- the same call (the same tool with the same arguments) three times,
- the same call and it fails three times, or
- twenty calls in a row that change no file and read no file it had not read
  before.

The ADE never stops the turn for you. The session shows **!** with *Looks
stuck* in the sidebar, counts as waiting on you (**Needs you**, **Go to Next
Waiting** and the waiting count), and a card docks on top of the composer:

- **Nudge** tells the agent what it is doing and asks it to try something
  else. Claude Code gets the note in the turn that runs; any other agent gets it
  as your next prompt, in the queue, once the turn ends.
- **Let it run** hides the card and watches the turn again from now.
- **Stop** stops the turn, as the Stop button does.

The card does not block the composer: what you type and send goes to the agent
as usual. The Editora Agent has its own guard and stops a turn that repeats the
same call five times.

## Side panes

The rail at the window's right edge has a button per pane (you can reorder,
hide and move them: [Moving and hiding the side panes](#moving-and-hiding-the-side-panes)),
by default in the order of their keys: Diff, Plan, Terminal, Files, Run, Problems, PR, Preview, History
and Git (`Ctrl+Alt+1` … `9`, then `0`), then Debug, which has no key of its
own. Point at a button to see its pane's name and key. Press
one to show that pane and move into it; press the
button of the pane shown to hide the column and go back to the transcript. The
**×** in the pane's title row hides it too. A pane's key moves into it when it
shows but the keyboard is elsewhere, and hides it when the keyboard is already
in it. **Window → Side Panes** and the command palette (**Side Pane: Diff**,
**Side Pane: Plan**, …) do the same. The panes follow the session open in the
transcript; the folder panes follow the folder it works in (its worktree, else
its project).

The side pane is closed until you open it, and it never opens by itself when
the agent changes a file or runs something. Instead, while it is closed, the
rail's buttons carry badges about the session you are looking at:

- **Diff**: how many files the agent changed that you have not kept yet.
- **Problems**: how many errors and warnings the language servers found in the
  files this session changed; amber for warnings, red once there is an error.
- **Run**: a green dot while the agent runs a command or the folder's tests run;
  otherwise, in amber, how many lines the session changed that the folder's
  coverage report says no test ran ([Untested changes](#untested-changes)).
- **PR**: a dot for the pull request's checks: green when they pass, amber while
  they run, red when one fails.
- **Plan**: how many tasks of the plan are done, as *2/5*.
- **Git**: what the branch waits for. A red count of conflicts; else an amber
  dot while a merge or rebase is in progress; else the commits to push, as
  *↑2* (*↑2↓1* in amber when there are commits to pull too, *↓1* when there
  are only those). Nothing when the branch is up to date with the one it
  tracks.
- **Debug**: a green dot while a debug session runs in the folder, amber
  while one is paused.

The button's tooltip says the same in words. Each session remembers its own
side pane: whether it was open, which pane, and how wide. Switch sessions and
each comes back as you left it; a new session starts with the pane closed.

In a window narrower than 1,100 pixels the side pane lies over the transcript
from its own edge instead of squeezing it. **Esc**, or a click outside it, closes
it (in the Terminal and Preview panes, Esc goes to the shell or the page
first). Widen the window and it sits beside the transcript again.

A pane with nothing in it yet offers what to do next: the Run pane, before any
run, has **Run Tests** and, when the project has a run configuration the ADE
can start (or an IDE window on the folder can), or project files that name how
it runs, **Run App**; the PR pane offers **Open PR…** once the session's
branch has commits; Preview puts the keys in its address field and offers the
address of an app that runs from the folder.

The agent of the session you are looking at can show you a pane when you
should look at it, such as the Diff after a change, or a file at a line in
Files. It never moves the keyboard, so what you are typing in the composer
stays there, and it cannot show the panes of a session you are not looking
at.

A pane that is hidden does no work, so having many sessions costs nothing extra
in the panes you are not looking at. Shift+F10 or the Menu key opens a row's
menu in every pane. A pane with nothing to show is its one sentence, with no
empty list under it.

**Ask the Agent**, on a failed test in Run, the untested changes in Run, a
problem in Problems and a failed check in PR (a button and a row-menu entry; **Side Pane: Ask the Agent** in the
command palette), puts a prompt about that row in the composer: the test with
its failure and stack, the problem with its file and line, the check with the
end of its log. Read it, change it if you like, and send it; Editora never
sends it for you.

### Moving and hiding the side panes

You can arrange the rail and the side panes to suit you, and the ADE keeps the
arrangement for the next time it opens:

- **Reorder the rail.** Drag a button up or down the rail; an accent line shows
  where it will land. Or right-click it and choose **Move Up** or **Move Down**.
  With a pane open, **Side Pane: Move Its Rail Button Up** and **… Down** in the
  command palette do the same. A pane keeps its key wherever its button sits.
- **Hide a button.** Right-click it and choose **Hide from Rail**. The pane
  still opens by its key, **Window → Side Panes** and the command palette; the
  status bar says so, with **Undo**. To bring a button back, right-click the
  rail and tick the pane under **Rail Buttons**, or open the pane and choose
  **Window → Side Panes → Show or Hide the Open Pane's Rail Button**.
- **Move the side panes to the left.** Right-click the rail and choose **Move
  Side Panes to the Left**, or **Window → Side Panes → Move Side Panes to the
  Other Side**. The pane column and its rail go to the window's left edge, and
  the sessions list moves to the right. Do it again to put them back.
- **Hide the rail.** Right-click it and choose **Hide Rail**, or **Window → Side
  Panes → Show or Hide the Pane Rail**, which also brings it back. The panes
  still open by their keys, the menu and the palette.
- **Reset Layout** (on the rail's right-click menu, and **Window → Side Panes →
  Reset Side Pane Layout**) puts every button back in its first order, shows
  the rail and returns the side panes to the right edge.

### Plan

The open session's current plan: *2 of 5 done* with a progress bar, then one row
per task with ☐ to do, ◐ in progress or ☑ done, and the agent's priority
(High, Medium, Low) when it sent one. A new prompt empties it until the agent
sends that turn's plan. **Plan: Copy Task** (also your Copy chord) and **Plan:
Copy Plan** copy as a Markdown checklist.

Over the tasks it shows the plan that waits for your answer, and after you
approve it, the approved plan (*Approved plan, turn 3*) while the agent
carries it out. A task you selected stays selected as the agent updates the
plan, and a comment you started writing waits for you when you come back to
that session. In the comment field under the tasks, **Enter** sends the comment
to the agent (about the selected task, when one is selected) and
**Shift+Enter** starts a new line, as in the composer.

Under it all, folded, **Earlier task lists** keeps every task list the agent
sent in this session's earlier turns, newest first: when it arrived, how far
it got (☑ **Finished**, or ◌ **Stopped** with tasks left), *N of M done*, and
its first tasks. **Plan: Copy Task List** copies the selected one. (This was
the Tasks pane; **Side Pane: Task Lists** now shows the Plan pane.)

Under the plan, **Decisions** lists what you decided in this session, as
[Compaction and Decisions](#compaction-and-decisions) explains: the kind
(*Answered*, *Plan approved*, *Plan rejected*, *Always allowed*, *Refused*,
*Pinned*) and the
words. **×** on a row takes it out of the list. It hides while the list is
empty.

### Diff

What the open session changed, file by file and hunk by hunk: a quick look
beside the transcript. **Open review** (at the right of its tools) opens
[review mode](#review-mode) for the whole review. The box at the top picks
what to compare:

- **the branch** (first, for a session in a worktree): the worktree against the
  point where its branch left its base, committed and uncommitted, new files
  included;
- **Agent changes not kept yet**: what the agent wrote that you have not kept;
- **a turn**: what that turn wrote. A turn summary's **Review** opens this.

Each file shows its path in the session's folder (a long one gives up its folders
first; hover for the whole path), its `+N −M` counts and which turns wrote it;
each hunk shows its lines, in the file's syntax colours.
An added line that the folder's coverage report says no test ran has a red bar
in its gutter ([Untested changes](#untested-changes)).

![The Diff pane beside a finished session whose turn is marked Checked: the Branch scope is chosen, with 2 files, 3 hunks, 1 kept; the kept hunk at line 23 of Shelf.java is folded to its heading, and the hunks at line 64 of Shelf.java and line 43 of ShelfTest.java show their removed and added lines](/screenshots/docs/ade-diff-pane.png "A worktree session's branch against its base, with one hunk kept.")

#### Keep and Undo

- **Keep** (`K`) on an agent hunk marks it reviewed: it leaves the list, and
  the file's other hunks stay. Keep changes no file.
- **Keep** on a branch hunk folds it as kept, while the window is open — a
  reading aid, not a Git change. `K` again unfolds it.
- **Undo** (`U`) puts the hunk's old lines back in the file: one undoable edit
  in an open buffer, or a write with a Local History copy first for a closed
  file. The status bar offers **Undo** to bring the hunk back. If the file has
  changed since the pane read it, nothing changes and the status bar says so.

After Keep or Undo the next hunk is selected, so `K K K` walks the list. On a
file row, **Keep** and **Undo** (and `K` and `U`) act on every hunk of that
file. **Keep All** in the row menu (**Diff: Keep All**) keeps every file
listed. Each button's tooltip names its key.

**Mark as Reviewed** (`R`) on a file folds its hunks away in every scope until
its text changes again; the session remembers it. **Send comments** (`S`) sends
every open review comment on the session's files to its agent as one prompt,
grouped by file and line.

| Key | Does |
| --- | --- |
| K | Keep the hunk (a kept branch hunk: unkeep it); on a file row, the whole file |
| U | Undo the hunk; on a file row, the whole file |
| Alt+↓ / Alt+↑ | Next / previous hunk, wrapping at the ends |
| Alt+Shift+↓ / Alt+Shift+↑ | Next / previous file |
| F | Go to a file: type part of its path, Enter goes there, Esc goes back |
| H | The selected file's [history by turn](#a-files-history-by-turn) |
| ← / → | Collapse / expand the file (on a hunk, its file) |
| Enter | Open the hunk's first changed line in the IDE (on a file row: the file) |

In a long diff, the **Go to File** button beside **Send comments** (or `F`)
lists the files: each with its folder, its `+N −M` counts and whether you have
reviewed it. Type part of a path to narrow the list; moving in it shows the
file, Enter stays there and Esc goes back to where you were.

The arrow before each file's name collapses its hunks under it, and expands
them again (`←` and `→` on the file or one of its hunks). **Collapse All**
beside **Go to File** collapses every file, so the list shows one row a file;
it then reads **Expand All**. A collapsed file's changes still count: **Keep**
on its row keeps them all.

The same actions are **Diff: Keep Hunk**, **Diff: Undo Hunk**, **Diff: Next
Hunk**, **Diff: Previous Hunk**, **Diff: Next File**, **Diff: Previous File**,
**Diff: Go to File…**, **Diff: Collapse or Expand File**, **Diff: Collapse All
Files**, **Diff: Expand All Files**, **Diff: History by Turn**, **Diff: Open
Selected in IDE**, **Diff: AI Review** and **Diff: Refresh**.

#### AI review

**AI Review** at the top of the Diff pane (or **Diff: AI Review**) has a
second agent look over what the pull request would hold before you open it:
the worktree's branch against its base, or the uncommitted changes when the
session has no worktree. It is an agent of the session's own kind and model,
and it works on its own: nothing of it goes into the session's transcript.

- **It only reads.** It runs in the agent's read-only or plan mode, every file
  change and every permission it asks for is refused, and it is given no
  Editora tools. An agent that has no such mode and would act without asking
  is not run.
- **It spends tokens**, so it runs only when you ask. While it runs, a line
  under the buttons says what it is reading, and **AI Review** turns into
  **Stop**, which stops it. The status bar says what it found, and what it
  cost when the agent reports it.
- **Its findings** land as review comments under their lines, in the Diff
  pane, in review mode and in the IDE. Each one says how much it matters
  (Blocker, Important, Minor or Nit) and what kind it is. The pane switches to
  the scope that was reviewed, so they show.
- **Fix** on a comment sends it alone to the session's agent to fix, as
  **Send comments** does for all of them. **Dismiss** on a finding sets it
  aside: a later review does not raise it again.
- **Running it again** leaves out what is already raised and still open, and
  what you dismissed.

#### A file's history by turn

**History** on a file's row (or `H`) shows that file's versions on a strip, oldest
first, in the list's place:

- **Before the session**: the file before the first turn that changed it;
- **Turn N**: the file as each turn that changed it left it;
- **Changed outside**: a version written between two turns, or after the last,
  by you or another tool: one Local History kept, or the one the next turn found;
- **Now**: the file now.

Click two points to see their diff, older above newer: at first, **Before the
session** against **Now**, all the session did to the file and what came
after. Hover a point for its time. A point in italics is a version nothing kept
any more.

**Restore This File to Here** puts this one file back to the point you chose
last. Local History keeps a copy of the file as it was first, so the restore can
be undone from Local History, and a file open in the IDE changes as one
undoable edit. Nothing else goes back: the session is not rewound and its other
files stay as they are. The agent's next prompt carries one line saying you
restored the file and to which turn, so it reads the file again rather than put
its own version back from memory. While a turn runs, restore is refused: stop
the turn or let it end first.

`Esc` or the close button goes back to the list. History reads the file's
versions only when you open it, and again when a turn ends while it is open.

### Terminal

A terminal in the session's folder: the IDE's own terminal, with its tabs, **+**
for another shell, find, links and settings. Each folder keeps its terminal
while a session works there, so switching sessions and back finds your shell as you
left it; the shells end when no session works in that folder any more, or when
the window closes. When a program still runs in one, Editora asks first,
before closing the window, quitting, or archiving or deleting the last session in
that folder, as it does for the IDE's terminals (Settings → Terminal → **Ask
before closing a terminal that is running a program**). A folder on another machine (SSH, WSL, a container) gets its
shell there. `Alt+PgDn` or `Shift+Esc` leaves the terminal. The ADE's own
keys still work while the terminal has the keyboard: the side panes, the
session commands (**New Session**, **Go to the Prompt**, **Toggle Sessions List**,
**Previous** and **Next Session**, **Choose Mode…**), the plan's and the permission
card's answers, and **Toggle Split View**. To keep one of them for the shell,
add it with a `-` in front to Settings → Terminal → **Commands that reach
Editora** (`-agent.newSession`, `-ade.toggleSplit`, or a whole group:
`-ade.*`). **Show in IDE** shows the IDE window's own
Terminal on that folder.

**Attach Selection to Prompt** (in the terminal's right-click menu, and
**Terminal: Attach Selection to Prompt** in the command palette) puts the
selected text into the composer as a chip, *Terminal: make*, and sends it with
your next prompt as a block of console text, with the tab and folder it came
from. With nothing selected it takes the last command and its output: with
shell integration on, exactly that command's rows; without it, the screen.

The session's agent can read this terminal too, with Editora's `terminal_read`
tool: the tab names, and the last lines (100 by default, at most 400) of the
active tab or one it names. It reads only while this session's folder has its
terminal open here, and secrets (tokens, keys, passwords) are hidden in what it
gets. It cannot type into your terminal: the agent runs its own commands in a
shell of its own.

### Files

A read-only tree of the folder over a read-only viewer of the selected file.
Each row shows its file type's icon, as the Project tree does, and the viewer
colours the file by its language in the editor theme's colours (a file past
160,000 characters is shown plain). Files the agent changed in this session are
marked ✎, and folders holding one •.
After **Rewind to Here…**, a file only the rewound turns changed loses its mark.
Enter or a double-click opens a file in the IDE (at the viewer's caret line
when the viewer shows that file). On an HTML file, the row menu's **Open in
Preview** shows the page in the Preview pane, served from the folder on this
computer, and it reloads each time the agent changes a file of the folder.
**Files: Refresh** reads the tree and viewer again. `.git` is left out.

Type in the filter field over the tree to list the folder's files whose path
contains what you typed, wherever they are (ignored folders such as `build/`
are left out). **Changed only** lists just the files the agent changed. Clear
both to see the tree again.

The viewer has line numbers and, over the text, a strip for reading code:

- **Outline**: the button is named by the symbol the caret is in
  (`Main › run`). Click it to list the file's symbols and choose one to go to
  its line. The symbols come from the folder's language server, or, without
  one, from the file's structure as the Structure tool window finds it.
- **Hover**: rest the mouse on a name to see its documentation.
- **Go to definition**: Ctrl+click a name (⌘-click on a Mac). Its definition
  opens in the same viewer; **Back** (the arrow at the left of the strip)
  returns to where you were.
- **Find References** lists the places a name is used under the viewer, each
  with its line. Enter or a click shows one; the × closes the list.
- **Quote** (`Ctrl+L`, `⌘L` on a Mac) puts the selection, or the caret's line,
  in the composer as a fenced code block headed by its path and lines, for
  example `src/Main.java, lines 12–18:`. It is not sent.

With debugging on (**Settings → Debugging**), a file that a debugger runs
(Java, Python, JavaScript and the others the IDE debugs) has a breakpoint
column beside the line numbers, as an IDE window's gutter does:

- **Click** beside a line to set a breakpoint there, and again to remove it.
  Your keymap's **Debug: Toggle Breakpoint** key (`F9` in the default keymap)
  does the same on the caret's line while the viewer has the focus.
- A red dot marks a breakpoint, a grey one a breakpoint that is turned off.
- An arrow marks the line where a debug session of the folder is paused.

These are the same breakpoints as the IDE's: one set here shows at once in an
IDE window's gutter on the same file, one set there shows here, and the Debug
pane lists them all.

Right-click the text for the same actions. Your keymap's keys for Go to
Definition, Find References, Show Documentation and Back work in the viewer
too. The viewer stays read-only: to change the file, open it in the IDE.

Hover, definition and references need the folder's language server. Editora
reaches it only while the viewer shows a file the server handles, and the
server may take a moment to start, or wait its turn when several heavy servers
(such as Java's) already run. Until it is ready, or when there is none, the
right of the strip says why those actions are greyed.

### Run

**Running**, at the top, lists the apps that run from the session's folder: a
server the agent started from its own shell (`./mvnw spring-boot:run &`), a
program an IDE window runs there, and anything else listening on a port with
its working folder in the session's folder. Each row has a short name (*Spring
Boot · DemoApplication*, *node server.js*), its ports, and where it came from:
*started by the agent*, *from the IDE* or *outside the ADE*. The list updates
every few seconds while the pane shows, and stops when you hide it.

- **Open** shows `http://localhost:<port>` in the [Preview](#preview) pane (in
  your own browser when Editora has no browser for the pane). Shift+Open, or
  **Open App in System Browser** in the row's menu, opens it in your own
  browser instead.
- **Log** shows the app's output: an IDE run's Run window, or, for an app the
  agent started, the file its command sent the output to (`> app.log`,
  `| tee app.log`), right under the app's row. With neither, there is no Log
  button.
- **Restart** stops the app, waits until it has ended, and starts it again the
  same way. It is there for an app started from this pane or by an IDE window;
  Editora does not know how to start one from a terminal or the agent's shell
  again. The agent hears of the new process with your next prompt.
- **Stop** ends the app. An IDE run stops as its own Stop button would. Any
  other process is stopped only after you say yes; it gets a few seconds to
  shut down cleanly, then it is ended. Editora never stops another user's
  process.

When source files changed after an app started, its row says so: *3 files
changed since it started*. Point at the line for the names of the latest ones.
It counts the files of the session's folder, not only those the app uses, and
leaves out tests, documentation, lock files, hidden folders and what Git
ignores. An app that reloads its source by itself gets no such line: Vite,
`next dev`, nodemon, `node --watch`, Uvicorn or Flask with reloading on, and
servers of plain files. Nor does one that runs under the debugger.

Tab moves through a row's buttons, Enter on a row opens it, and Shift+F10 or
the Menu key opens its menu. The commands are **Run: Open App in Preview**,
**Run: Open App in System Browser**, **Run: Show App Log**, **Run: Restart App**
and **Run: Stop App**.

An agent-started app's output under its row follows the file while the pane
shows: new lines appear as the app writes them, and a log that is rotated or
truncated starts again from its first line. Errors are red and warnings amber.
**Errors**, **Warnings** and **All** filter the lines; a Java stack trace or a
Python traceback counts as an error. Double-click a stack trace's line, or
press Enter on it, to open that file at the line in the [Files](#files) pane
(a file outside the session's folder opens in the IDE). When the output holds
an exception, **Ask the Agent** puts a prompt with the trace and the 20 lines
before it in the composer, for you to read and send. **Open in IDE** opens the
whole file in the IDE window, and × closes the output. Hiding the pane stops
following the file; the output is back when you show the pane again.

On Windows, Editora cannot read another program's working folder, so it lists
a program only when its command line names the folder
(`java -jar C:\work\app\target\app.jar`); one started with a relative path is missed.

**Run configurations**, under it, lists the run configurations the IDE saved
for the session's project (they belong to projects, so a folder that is no IDE
project has none, and the section hides). **Start** starts one in the session's
folder, its worktree when it has one, with no IDE window: its arguments,
environment and working folder are the configuration's. It then shows under
Running *started from the ADE*; **Log** opens its output, both streams, in the
IDE (a file of its own, replaced by its next start), and **Stop** ends it and
what it started without asking, as you started it here. Shell scripts, Make,
npm scripts, Node.js and Python start here.

A configuration that needs an IDE window has **Start** too, and its row says
so and why: Java and Spring Boot (the language server resolves them), the other
compiled and JVM languages, and one that runs on a deployment, in a terminal,
or with a before-launch step. It starts in the Run console of the IDE window
on the folder, as that window's own Run does, without bringing the window to
the front; with none open on the folder, one opens there first. Once its
program runs it shows under Running *from the IDE*. The IDE window runs one
program at a time, so a Start while it runs something says to stop that first.
Its menu also has **Show in IDE**. A configuration that names nothing to run
yet offers only **Show in IDE**, to complete it there.

A project with no saved run configuration, or a folder that is no IDE project,
gets the run its project files name instead, the first that fits:

- `mvn javafx:run` or `mvn spring-boot:run`, from a `pom.xml` with the JavaFX
  or Spring Boot plugin;
- `gradle bootRun` or `gradle run`, from a Gradle build with the Spring Boot,
  `application` or JavaFX plugin;
- the `dev` script of `package.json`, else its `start` script, run by the
  package manager its lock file names (`npm`, `yarn`, `pnpm` or `bun`). `dev`
  comes first because it is what runs while you develop: the `start` of a
  Next.js app serves a build you have to make first;
- `python manage.py runserver` for a Django project, else the first of
  `main.py`, `app.py`, `run.py` and `server.py`: a Flask or FastAPI app is
  served as Run File serves it (`flask run`, `uvicorn app:app`), any other file
  runs as a script. Python is the folder's `.venv` or `venv` one, else
  `python3`.

Its row says which file it was found in, and **Start** runs it in the
session's folder as it runs a script; a Maven or Gradle run uses the project's
`mvnw` or `gradlew` when it has one, else the Maven or Gradle command from
Settings. It also has **Debug**, on the session's own debugger, and the Debug
pane's **Debug App** takes it:

- a Python or npm one runs as a saved configuration of its kind does under
  the debugger (a Flask or Django server's views stop at your breakpoints
  too);
- a Maven or Gradle one starts as Start starts it, under Running with its log
  and Stop, but with the app's Java waiting for the debugger, which attaches
  once the build has started it: `javafx:run` runs it through a small script
  that adds the debugger's agent, `spring-boot:run` gets the agent in its JVM
  arguments, and a Gradle task gets `--debug-jvm`. The debugger attaches through
  the Java language server, so the project needs a Java file under
  `src/main/java`. Ending the debug session stops the run. A JavaFX app needs this: a plain Java launch of it fails, so the IDE
saves it no run configuration.

**Debug**, beside Start, runs a configuration under the debugger. A Python
script or module, a Node.js program and an npm script are debugged in the
session's folder with no IDE window, and the Debug pane shows the session. An
npm script runs under the project's package manager, with the debugger
attached to the Node.js programs it starts. Java, Spring Boot, the other JVM
and compiled languages are debugged in the IDE window on the folder (one opens if none has it), as its own Debug does. Shell
scripts and Make targets have no Debug. **Run: Debug Configuration** in the
command palette does the same for the configuration the keyboard is on.

A failed test with a source file has **Debug** under its failure, beside Ask
the Agent, and in its row menu: it runs that test again under the debugger,
stopping at your breakpoints, and shows the Debug pane. With an IDE window on
the folder, the test is debugged in that window. **Run: Debug Test** does the
same for the selected test, else the first that failed.

Whichever way it starts, the session's agent is told with your next prompt:
which configuration runs, where, its process id, and where its output goes, so
it uses the running app instead of starting another copy. It is told again
when the app stops, with its exit code. The note shows under your prompt.
**Run: Start Configuration** in the command palette starts the configuration
the keyboard is on, else the first one the ADE can start (or, with an IDE
window on the folder, the first one that window can).

Under it, the last test run in the folder, live: ◐ Running, ✔ Passed or ✖ Failed with
the counts, then one row per test, failures first, and the selected test's
failure under the list. These are the runs the agent starts with no IDE window
on the folder. When an IDE window has the folder open, the agent's runs go to
that window's Test Results instead, and the pane says so. Enter opens a test's
source in the IDE. **Run Tests** runs the folder's tests here, as the IDE's Run
Tests does, and says why when it cannot. A failed test's detail has **Ask the
Agent**.

#### Untested changes

When the session's folder has a coverage report, **Untested changes**, above
the test run, lists the lines the session's change added that no test ran,
grouped by file, and says how old the report is: *2 changed lines in 1 file ran
under no test. Report written 5 minutes ago.* Editora reads the reports the
tools write where they write them: JaCoCo from Maven or Gradle
(`target/site/jacoco/jacoco.xml`), LCOV from Jest, Vitest or c8
(`coverage/lcov.info`), Cobertura from coverage.py (`coverage.xml`) and Go's
cover profile (`coverage.out`), at the folder's root and in each folder right
under it. A line that ran only in part (one branch of an `if`) counts as run.

The change is the one the [ship track](#the-ship-track) counts: a worktree
session's branch against its base, committed or not, else what is uncommitted.
A file changed after its report was written is marked *changed after the
report*: its lines may have moved, so run the tests with coverage again. A
source file the report never mentions says *not in the report*. Click a line
(or press Enter on it) to see its hunk in the [Diff](#diff) pane, where such
lines carry a red bar in their gutter. **Ask the Agent** puts a prompt in the
composer asking for tests for those lines, naming each one.

Editora never runs the tests with coverage itself. When the folder has no
report, the section says which command would write one for its build, such as
`mvn verify` with the JaCoCo plugin. The section looks again when you show the
pane, when a turn ends and when a test run in the folder ends; a report that has
not changed is not read again. With nothing added by the session, it does not
show. The agent can read the same list with the `coverage_of_changes` tool.

### Problems

What the language servers report about the files this session changed, errors
first: *Errors 0, warnings 1, other 0, in the files this session changed (1).
Checked by Eclipse JDT.* The summary names the language servers that checked
the files; when none checks them here, it says so instead of reporting no
problems. Enter or a double-click opens the line in the IDE. When an IDE window
has the folder open, its own Problems window has the report, and the pane says
so.

### PR

The session's pull request, read through `gh` (GitHub) or `glab` (GitLab) the same
way as the IDE's GitHub and GitLab tool windows.

- **No pull request yet:** the session's branch against its base (*agent/fix →
  main: ahead 3, behind 1*), whether it is pushed, and **Open PR…**.
- **What the pull request's page says**, under its title and state: who opened
  it and when, its size (*+973 −197 · 11 files changed*), whether it can merge
  (✗ *Merge conflicts with main* in red, ! *Behind main* or *Blocked* when a
  required review or check is missing, ✓ *ready to merge*), its reviews
  (*Approved by …*, *Changes requested by …*, *Waiting on …*), its labels,
  assignees and milestone, and its description, folded to a few lines with
  **Show more**. GitLab tells no reviews in the same answer, so there the line
  names the reviewers only. The branch line counts commits against the base the
  pull request merges into, even when the session started from another branch.
- **A pull request:** its title, state and checks, the checks list (✓ passed,
  ✗ failed, ○ pending) and the review comments, unresolved first. Enter or a
  double-click on a comment opens its file at its line in the IDE; on a check,
  it opens the check's log in your browser. Right-click a comment or a check to
  open or copy it. **Open in Browser** opens the pull request on the forge's
  site, and **Show in IDE** in the IDE's review view.
- **Commits:** the commits on the session's branch that its base does not have,
  newest first, with or without a pull request: each one's subject, short hash
  and how long ago it was made. A commit the session made, by the agent running
  `git commit` or by the ADE's **Commit…**, shows **Turn N**: click it (or
  right-click the commit and choose **Show the Commit's Turn**) to scroll the
  transcript to that turn. Any other commit says *Not from this session*. Enter
  or a double-click opens the commit in [Review mode](#review-mode), read-only.
  At most the newest 200 are listed.

**Open PR…** (also **Session: Open PR…** in the command palette) drafts
the title and description from the session's title and its last recap. You can edit
both, and tick **Open as a draft**. Nothing is pushed until you confirm. Then it pushes the branch, opens the
pull request against the base, and the session remembers it. When something is
missing (no remote, `gh` not installed, not signed in, nothing to offer), it
says what.

When a session has a pull request, a thin banner over the transcript shows its
state and checks. **Fix checks** appears when a check failed. It puts a message
in the composer naming the failed checks, with the end of their log, for you to
read, edit and send. It never sends it. The pull request is read again only
while the ADE window has the focus and the session is shown, less and less often
the longer nothing changes.

When the pull request is merged, the session is archived, with Undo in the message
line. Its worktree stays until you remove it. To keep merged sessions in the
list, turn off **Settings → AI Agent → ADE sessions → Archive a session when its
pull request merges**; the message line then only says that it merged.

#### Auto-fix

The **Auto-fix** switch in the PR pane's head, beside Refresh, watches the
session's open pull request while the ADE window is open, whether the session is shown
or not and whether the window has the focus or not. It is off for every pull
request until you turn it on. **Session: Turn Auto-fix On or Off** in the command
palette, and in the Session menu under Pull Request, does the same for the
shown session.

While it is on, a line under the checks says when Auto-fix last read the pull
request and what it found there: a failed check, a merge conflict with the base,
or a new review comment from someone who can write to the repository. Comments
that were there when you turned it on are not counted. It reads the pull request
every 30 seconds at first, then less and less often while nothing changes, and
again at once when a turn ends in a session on screen. All the watched pull requests
together stay under 300 requests an hour. When GitHub's rate limit is reached,
the line says until when Auto-fix waits.

When it finds something, Auto-fix starts a turn in the session with what
happened: the failed checks with the end of their logs, the files in conflict
with the base, or the new comments. The logs and comments are passed to the
agent as data, not as instructions, and secrets in the logs are hidden first.
The agent fixes, runs the narrowest check, commits and pushes, in the session's own
mode: in Ask or Edit it still asks you first.

The turn's prompt is not drawn as yours. It is an **Auto-fix card**, ⟳ Auto-fix
with what woke it ("PR #12 · checks failed (build)"), and **What Auto-fix sent**
folded under it: press it to read the whole prompt, logs and comments included.
The card has Copy and Rewind to Here, but no Edit, and Up in the composer skips
it. When Auto-fix has read the pull request again after the turn, a **Result**
line follows it: the commit it pushed (and whether that was a fast-forward), "no
push", or why Auto-fix stopped, with how many of the hour's fixes are used. A
session log keeps both; an older Editora shows the card as a plain prompt.

Auto-fix waits for you:

- while a turn runs or the session asks you something, and after the prompts you
  queued, which always go first;
- while the worktree has uncommitted changes: commit or stash them first;
- while the folder is on another branch than the pull request's.

While it waits on uncommitted changes, the PR pane offers **Fix anyway**, which
lets one turn go with the changed files named to the agent (it commits only what
the fix needs), and **Turn off**. **Session: Auto-fix Anyway** in the command
palette does the same.

A session whose agent was let go while idle, or that was never opened since the
ADE started, is resumed for the turn.

While Auto-fix is on, the session's agent cannot force-push, rebase, or merge or
close the pull request, in any mode: the Claude Code CLI is started with rules
that deny those commands, and the Editora Agent refuses them. After each
Auto-fix turn the pull request is read again, and if the turn merged or closed
it, turned on auto-merge, or rewrote the branch's history, Auto-fix stops and
says so in the session. Editora does not undo it.

At most three Auto-fix turns run in an hour; a fourth event pauses Auto-fix until
the hour has room again. It stops when the same check still fails after three
fixes, after two turns in a row that failed, or when a merge did not solve a
conflict. Auto-fix itself only reads the pull request: the pushes are the
agent's. While it is on, the PR pane, the banner and the sidebar show what its
reads found, so the pull request is not read twice.

It turns itself off, and the line says why, when the pull request is merged,
closed or deleted, when the session is archived, or when the session's mode is changed
to one that never asks (bypass permissions, YOLO, full access). The switch can't
be turned on, and the line says why, when there is no open pull request, when
`gh` or `glab` is missing or not signed in, in Plan mode, in a mode that never
asks, or when another session already runs Auto-fix for the same pull request.

After a stop the PR pane offers **Turn on again**; what Auto-fix handled stays
handled. To stop it everywhere at once, **Session: Turn Off Auto-fix for Every
Session**. A check you never want acted on: right-click its row in the PR pane
and choose **Ignore for Auto-fix** (**Watch for Auto-fix** undoes it). The session
keeps the list.

The sidebar shows Auto-fix as a small wrench at the top right of the row's pull
request icon: plain while it watches, ringed while its turn runs, struck through
when it is paused or stopped. The row's tooltip and what a screen reader says
end with "Auto-fix on", "fixing", "paused" or "stopped", and the row's menu has
an **Auto-fix** item. A hold or a stop marks the session unread. The banner above
the transcript ends with "Auto-fix on", and its **Fix checks** says that Auto-fix acts
by itself.

Desktop notifications: what Auto-fix did (a push, no push, a hold, a pause, a
stop, a rate-limit wait of more than an hour) is posted when you are not looking
at the session; the "done" of its turn is not posted as well. That it started a
turn is not posted unless you ask for it.

In **Settings → AI Agent**, the **Auto-fix** group sets:

| Setting | Default |
| --- | --- |
| Auto-fix turns per pull request in an hour (1–10) | 3 |
| Stop when the same check fails after this many fixes (2–10) | 3 |
| Act on merge conflicts | On |
| Act on review comments from | People who can write to the repository |
| Checks Auto-fix never acts on (names, `*` and `?` allowed, for every project) | None |
| Turn Auto-fix on for new pull requests (opened or adopted from the ADE) | Off |
| Notify me about what Auto-fix did | When I am not looking at it |
| Notify me when Auto-fix starts a turn | Never |

The switch is kept with the session: when the ADE opens again, Auto-fix resumes
where it was. An IDE window on its own watches nothing.

### Preview

The session's own browser tab, live. Editora drives your installed Chrome, Edge,
Chromium, Brave or Vivaldi, headless and on a profile of its own, so your own
browser's cookies and logins are never used. Type an address in the row at the
top: a full address, a host, `host:port`, or just a port (`5173` opens
`http://localhost:5173`). While the session has no page, its running apps are
offered as buttons. Then click, scroll and type in the page as in a browser.
Back, Forward and Reload are beside the address, **Open in Your Browser** after
it (**Preview: Open in Your Browser**), and the size list lays the page out at
the pane's size (Fit) or a phone's, a tablet's or a desktop's. The same list
sets the page's colour scheme: **Light** or **Dark** shows the page as it is
for a system in that scheme (CSS `prefers-color-scheme`), and **System** as
your system is; **Preview: Light Colour Scheme**, **Dark** and **System** do it
from the command palette. The scheme is the tab's, kept while the tab lives.
Shift+Esc leaves the page for the address. Nothing starts until you open an
address, and a hidden pane draws no frames. A `localhost` link in a session opens
here too; other links open in your own browser.

**Pop Out** (the last button of the address row) moves the page to a window of
its own, which you can make as large as you like and which keeps showing the
page while the pane is hidden. The pane says where the page went; **Bring Back**,
or closing that window, puts it back.

The session's agent can use the same tab through Editora's browser tools: open a
page of the app it runs, read it, click, type, press keys, take a screenshot,
and read the page's console and network. While it does, the pane says **The
agent is using this page**; **Stop** takes the page back. It never types into
a password field.

The agent opens without asking this computer's own pages (`localhost`), the
apps running from the session's folder, files in the session's folder, and sites you
opened in the pane. For any other site it asks first, once per site and session,
in the dock over the composer: **Allow once** lets it open that one page, **Allow
for this session** any page of the site until the session ends, and **Deny** keeps the
site from loading in this session at all; the agent is told not to ask again.
Typing a denied site in the address row yourself allows it again. Browser pages
(`chrome://`), files outside the folder and other kinds of address never open.

Under the page, the **Console** strip lists the page's errors and failed
requests: exceptions the page did not catch, `console.error` lines, and requests
that got no answer or an error status. It is folded by default; its header
counts them (*Errors: 1 · Failed requests: 2*), and so does a red number on the
Preview stripe button, even while the pane is hidden. **Clear** empties the list
until the page's next problem; a new page starts it again. **Preview: Show or
Hide Console** in the command palette folds and unfolds it. To copy lines,
select them and press `Ctrl+C` (`⌘C` on macOS), or right-click and choose
**Copy Console Lines**. Enter or a double-click on an error opens its file at
its line in the IDE, when the page's address is a file of the session's folder
(`http://localhost:5173/src/app.js:42` is `src/app.js`, line 42); bundled code
opens at the bundle's line, as source maps are not read. The agent reads the
same page's console and network, all of it and not only the errors, with what
came since its last look.

The console and network are recorded only once something asks for them: the
pane showing the tab, or the agent's first look. Each tab keeps the last 500
console lines and 300 requests. Request headers reach the agent only when it
asks, and the `Authorization`, `Cookie` and `Set-Cookie` headers are never kept.

### History

Every prompt you sent and everything the sessions made, in one list. **Prompts**
lists your prompts, newest first, with their turn and time; **Artifacts** lists
the files the agent changed or created (with the lines added and removed over
the session), the pictures you attached or a tool took, the plans the agent
proposed, and the links in its replies. **This Session** shows the session in
the transcript; **All Sessions** shows every session, closed and archived ones
included, each row naming its session. Type in the filter to narrow the list.

![The History pane beside a finished session: the Prompts tab in All Sessions lists two prompts, each with its turn, its time and its session](/screenshots/docs/ade-history.png "Every prompt of every session, newest first.")

In **This Session**, selecting a prompt scrolls the transcript to it, so ↑ and
↓ in the list walk the session from prompt to prompt. An artifact goes to the
prompt of the turn it came from. In **All Sessions**, Enter or a double-click
shows the row's session at that prompt. Enter on an artifact opens it: a file
in the IDE, a picture in the picture viewer, a link in your browser. The row's
menu also has **Use as Draft**, which puts a prompt back in the composer for
you to change and send, and **Copy**. The list keeps up while a session works.

In the transcript itself, `Ctrl+Shift+↑` and `Ctrl+Shift+↓` (`⌘↑` and `⌘↓` on
a Mac) jump to the previous and next prompt, as in the terminal; **Previous
Prompt** and **Next Prompt** are in **Session → Go To** and the command palette.

### Git

The repository the session works in (its worktree, else its project), read
only. At the top: the branch (*On branch feature/login*, or *Detached HEAD at
1a2b3c4*), how far it is from the branch it tracks (*2 commits to push to
origin/feature/login*, *Up to date with origin/main*, *Tracks no remote branch:
not pushed yet*), a merge, rebase, cherry-pick, revert or bisect in progress,
and what is uncommitted (*Staged: 2 · Changed: 3 · Untracked: 1*, conflicts
first). When the session's folder is deeper inside a repository, it also names
the repository's top folder.

Under it, a section per part of the repository, each folded or unfolded as you
leave it:

- **Uncommitted**: each file with its state as a letter (M, A, D, R, ? for
  untracked, U for a conflict, conflicts first) and in words.
- **Recent Commits**: the last 20, each with its short hash, author and date.
- **Branches**: the local branches, the current one first and marked ●, each
  with how far it is from its remote branch (↑ to push, ↓ to pull), or *gone*.
- **Remotes**, **Stashes**, **Work Trees** (when the repository has more than
  one; the session's own is marked ●) and the newest **Tags**.

A section with nothing in it is left out. Enter or a double-click opens a file in
the IDE, and a remote's page (GitHub, GitLab, …) in your browser; on a commit or
a branch it shows the IDE's Git Log. **Show in IDE** does that too. Copy (the
row menu, or your Copy chord) copies a file's path, a commit's full hash, a
branch's name or a remote's URL.

The pane reads the repository again when the agent's turn ends, when a command
or edit of the agent ends, when you come back to the window after using Git
somewhere else, and with its ↻ button (**Git Pane: Refresh**). To commit, push
or open a pull request, use the session header or the PR pane.

### Debug

The debug sessions of the folder the session works in: the ones the agent
started with **debug_test** (see [The agent debugs a test](#the-agent-debugs-a-test)),
and the ones you started. With nothing debugged, the pane offers:

- **Debug Tests**, which runs the folder's tests under the debugger, as Run
  Tests runs them, stopping at your breakpoints. It debugs Maven and Gradle
  builds with Java tests; for one test in another language, use **Debug** on
  its row in the Run pane.
- **Debug App**, when the project has a run configuration a debugger runs: the
  first Python or Node.js one, else the first one an IDE window debugs.

While a session lives, the pane shows:

- **The status line** names the session, who started it (you or the agent) and
  whether it runs or is paused. With more than one session, a button per session
  picks the one shown.
- **Continue, Step Over, Step Into, Step Out and Stop** act on it. While a
  session is paused, the IDE's debug keys work in the ADE window too: in the
  CUA keymap `F5` continues, `F10` steps over, `F11` steps into, `Shift+F11`
  steps out and `Shift+F5` stops. Once you step or
  continue, the session is yours: the agent's next **debug_step** on it asks
  first.
- **Stack** lists the frames of the stop. Selecting one shows its variables;
  Enter or a double-click opens the frame's line in the IDE.
- **Variables** shows the selected frame's scopes. A variable with children
  opens on demand.
- **Console** shows the program's output and what you evaluate in the field
  under it, in the paused frame.
- **Breakpoints** lists the folder's breakpoints, yours and the agent's, with
  whether the debugger bound each one. Delete removes the selected one from the
  IDE windows too; Enter opens its line. To set one, click beside its line in
  the Files viewer ([Files](#files)).
- **Ask the Agent** drafts a prompt about the stop, with its stack and
  variables, in the session's composer. Nothing is sent until you send it.

When a session pauses, every session working in that folder gets a
**Paused** card in its transcript, with why it paused and where. Click it to
show the stop in the Debug pane. The session's row in the sidebar shows a pause
mark while the session stays paused. The session's log keeps a plain
*Paused at …* line.

With an IDE window on the folder, the pane shows that window's session and its
buttons act on it; the window's Debug window has the rest. While an ADE
session debugs the folder, the IDE window's Debug window says so, and the
window starts no debug session of its own until the ADE's ends.

**The agent's edits in a running Java program.** When the agent changes a Java
file while a Java session runs, the program takes the edit as
**Settings → Debugging → Apply code changes to a running Java program** says:
*On save* loads it at once, *Only with Debug: Apply Code Changes* waits for
**Apply Code Changes** in the pane, and *Never* keeps the old code.
The console says how it went, and so does the agent's next debug tool result,
so the agent knows whether the running program has its edit. A method already
running keeps its old code until it is called again; a change Java cannot load
(a new method or field) needs a new session.

**How long a session lives.** A session ends when its program ends, when you
or the agent stop it, or when its chat ends. One left paused 30 minutes with
nobody stepping it, reading it or showing it in the Debug pane ends too, with
a line in its chat that says so. While the agent's own session lives, its chat
is not counted as idle, so the agent is not released under it.

## Keyboard reference

The ADE uses your [keymap](/docs/keymaps). The chords below are the CUA keymap's
(Ctrl becomes ⌘ on a Mac) and the Emacs keymap's; the IntelliJ IDEA, VS Code and
Sublime Text keymaps match CUA except where noted.

| Action | Command | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Open the ADE / Show IDE window | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| New session | `agent.newSession` | `Ctrl+Shift+N` or `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` or `C-S-u` |
| Focus the composer | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Show or hide the sidebar | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Previous / next session | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Next / previous region | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Command palette | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Every key, in a list | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Next session waiting on you | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| First to ninth session in the list | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Diff, Plan, Terminal, Files, Run, Problems, PR, Preview, History, Git pane | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Allow once | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Allow for this session | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Reject | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Mark read or unread | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Pin or unpin | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archive | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Open or close the split view | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Choose the mode | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Next mode | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |
| Implement the plan | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Reject the plan | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Find in the transcript | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Search sessions | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

In the Sublime Text keymap on Linux and Windows, previous and next session are
`Ctrl+Alt+Shift+[` and `]`. The IntelliJ IDEA keymap's palette is
`Ctrl+Shift+A`, and VS Code's also opens on F1. In the IntelliJ IDEA keymap on
a Mac, `⌘1` … `⌘9` stay its tool windows, so the sessions are `⌃1` … `⌃9`.

In the ADE, the key that toggles a comment in the editor (`Ctrl+/`, or `M-;`
in Emacs) lists every key of the window instead: the command palette, showing
only the commands that have a key. Your keymap's Find and Find in Files keys
find in the transcript and search the sessions, from anywhere in the window.
The tooltips of the composer's mode and model chips and of **Send** name their
keys, and the chips' menus open upward, over the transcript. These keys do nothing in an IDE window,
where the command is not there: the key goes on to what has the focus.
**Session → Stop the Turn** has no chord of its own; Esc in the composer stops the turn.
In the Files viewer `Ctrl+L` (`⌘L`) is always **Quote**, also in the keymaps
that bind it to something else (Select Line in VS Code and Sublime Text,
recenter in Emacs); elsewhere in the window it keeps your keymap's meaning.

Keys inside a focused list or field:

| Where | Keys |
| --- | --- |
| Sessions list | Enter opens, F2 renames, Delete (`⌘⌫` on a Mac) archives (deletes an archived session), ↑ ↓ skip the headings, typing goes to the filter and Backspace edits it, Shift+F10 or the Menu key opens the row menu |
| Composer | Enter sends (queues while a turn runs), Shift+Enter adds a line, Esc stops (and pauses the queue), `@` mentions, `/` commands, ↑ ↓ earlier prompts |
| Diff pane | K keeps, U undoes, Alt+↓ / Alt+↑ next / previous hunk, Alt+Shift+↓ / Alt+Shift+↑ next / previous file, F goes to a file, ← / → collapse / expand a file, H shows the file's history by turn, Enter opens in the IDE |
| Transcript | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter or Space opens a tool call or a picture's thumbnail; Alt+↑ / Alt+↓ move to the previous / next card, the Menu key opens its menu, Esc lets go; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) jump to the previous / next prompt; Ctrl+F (your keymap's find) finds in it |
| Picture viewer | Ctrl+C copies the picture, Ctrl+S saves it, Esc closes |
| Request docked on the composer | Enter in the empty composer allows once, text and Enter rejects with that reason; on the dock ← → choose, Enter answers, Esc rejects, ↑ ↓ step between waiting requests |
| New session dialog | Space or Enter flips the **Own worktree** switch |
| History pane | ↑ ↓ walk the prompts (This Session), Enter shows the prompt or opens the artifact, Down in the filter moves into the list, Esc clears the filter |
| Files viewer | `Ctrl+L` (`⌘L`) quotes the selection in the composer, Ctrl+click (⌘-click) goes to the definition, your keymap's Go to Definition, Find References, Show Documentation and Back keys work on the caret; in the references list Enter shows the place, Esc closes the list |

## What needs an IDE window

The ADE is for running and reviewing agents. For these, use an IDE window
(**Show IDE window**):

- **Editing files yourself.** The Files pane and the Diff pane only read and
  keep or undo; every **Open in IDE** goes to an IDE window.
- **Settings**, including keymaps and the always-allowed requests. **View →
  Settings…** opens an IDE window's Settings on **AI Agent → ADE sessions**.
  With no IDE window open, it offers the ADE's own settings at once (**ADE:
  Change Setting…**: its notifications, auto-advance, keep-awake, the branch
  prefix of a new worktree and archiving on merge), with a
  link that opens an IDE window on the whole of Settings. A few others are in
  the ADE's Command Palette too, under the IDE's names, so they work with no IDE
  window open: **Agent: Give the Agent Editora's Tools** (Editora's tools for the
  sessions' agents), **Agent: Ask
  the Agent to Prefer Editora's Tools**, and **Theme: Set App Theme…**, **Theme:
  Set Editor Theme…** and **Theme: Reload User Themes**. A new session follows a
  switch at once. A running session gets the tools, or the preference, when its
  agent starts again; turned off, the tools reach no session started after that.
- **The agent's window-only tools.** A session with no IDE window on its folder
  can read, search, edit, use Git, the language servers, Local History, review
  comments, run tests and [debug them](#the-agent-debugs-a-test), but is not
  offered the Spring Boot tools, edit proposals or showing a file. Open the
  folder in an IDE window to give the agent those.
- **Program runs and test results for a folder an IDE window has open.** The
  Run pane's test results and the Problems pane show only what runs without
  a window; the Run pane's Running section lists the window's own runs too.
- **Java, Spring Boot and compiled-language run configurations**, and any run
  configuration on a deployment, in a terminal or with a before-launch step,
  run in an IDE window. The Run pane's **Start** runs shell, Make, npm,
  Node.js and Python ones itself, and starts the others in the IDE window on
  the folder, opening one when none is.

Editora's own tools need no IDE window and no MCP setting: a session's agent
gets them (diagnostics, definitions and references, test results, local
history), and a search or question that names no file is about the session's
folder. With the [MCP server](/docs/mcp) off in Settings, the server still runs
for the ADE's sessions, but only they can call it: each session's agent has a
key of its own, and its calls stay in its own folder. Your other MCP clients
need the setting on, as before.

## The agent debugs a test

A session's agent can run a failing test under the debugger to see why it
fails, with no IDE window open: Java tests (Maven or Gradle), Python tests
(pytest or unittest) and Node tests (`node --test`). It uses the same tools as
in an IDE window: **debug_test** runs the test with the breakpoints it picks
and gets back where it stopped (the call stack and the variables), then
**evaluate**, **debug_step**, **debug_state** and **debug_stop**, and
**breakpoints** lists, sets and removes breakpoints. The Editora Agent has
them built in; Claude Code, Codex and other agents get them from Editora's
[MCP server](/docs/mcp#debugging).

- **You are asked first.** Starting a debug run asks, and so does each
  expression the agent evaluates, since it can run code in the program. Steps,
  stops and breakpoints do not ask. In Plan mode the agent only reads.
- **Breakpoints are yours.** The agent's breakpoints go into the same list as
  the ones you set in an IDE window: they show in its gutter, and yours stop
  the agent's run too.
- **The session goes on after the turn,** until the agent or you stop it, so the
  agent can read it again in the next turn. Each folder runs at most four
  debug sessions and Editora eight; a start past that is refused, and nothing
  is stopped to make room.
- **With an IDE window on the folder,** the agent debugs in that window: the
  run shows in its Debug window, where you can step or take it over. While a
  debug session the ADE started is still on the folder, the agent's calls stay
  in the ADE until it ends. An IDE window on the main checkout does not take
  over a session's worktree.

You follow and steer the agent's session in the [Debug pane](#debug).

## The agent applies its edits

After it changed code, a session's agent can call **apply_changes** to make
what runs from the session's folder run it. A Java program under the debugger
loads the edits, as your **Hot code replace** setting says. An app you started
from the [Run pane](#run) that is behind its source is restarted, as its
**Restart** does, and the agent hears when it is up again or why it is not.
The Editora Agent asks you before a restart, and **Allow for this chat** covers
that app only; other agents ask as they do for any tool that runs code. An app
that Editora did not start is never stopped. See
[Running apps](/docs/mcp#running-apps).

## Not there yet

The ADE is alpha. These are coming:

- branch hunks kept between sessions.

## Troubleshooting

**Nothing happens when I open or send to a session.** The status bar says *AI is
off, so no agent can run*: press **Turn on AI** beside it, or turn on
**Enable AI** and the **AI Agent** in [Settings → AI](/docs/ai#turning-it-on)
from an IDE window.

**The agent did not start: the folder is not trusted.** You declined the trust
question. Open the session again and trust the folder, or trust it in
[Trusted folders](/docs/trusted-folders).

**The IDE says the chat is "Already running elsewhere".** The ADE (or another
IDE window) runs that chat, and Editora brought it forward instead of starting
a second agent. Use it there, or stop it there first.

**A resumed session shows no earlier turns.** The session was started before
Editora kept transcript logs, and its agent does not send the old conversation
back when a session resumes. New prompts still work, and the agent still has its
context.

**The worktree could not be made.** Read the red message in the status bar or
**View → Message Log**: a base that names no branch, a repository with no
commit yet, or a branch name already in use. Fix the field and start again, or
choose **Start without a worktree**.

**Undo in the Diff pane did nothing.** The file changed since the pane read it.
The status bar says so; look at the hunk again, or use **Diff: Refresh**.

**The keys shown are Emacs keys.** Editora starts with the Emacs keymap until
you choose another on the IDE's Welcome page or in **Settings → Keymaps**. If
the ADE is the only window, open an IDE window (`C-x 5 a`) to pick one.

**The window is blank until I click (Windows).** Seen once when another window
covered the ADE as it started. Click the window; if it happens again, please
[report it](/docs/troubleshooting).
