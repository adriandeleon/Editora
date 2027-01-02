# ADE side panes

Milestone M4 in [ade-plan.md](ade-plan.md). The ADE window's right-hand column holds one side pane at a time, chosen
from a stripe of ten pane buttons. All ten work:

- **Plan** (PR #2177, with the Tasks pane's lists folded into it since the UI/UX review, W19), which follows the shown
  chat's transcript;
- **Diff**, which came with the worktrees of milestone M5 ([ade-worktrees.md](ade-worktrees.md));
- **Terminal**, **Files**, **Run** (once Run / Test) and **Problems** (the second part of M4), which follow the folder the shown
  chat works in, through the folder's services from M2 ([ade-m2-project-services.md](ade-m2-project-services.md)).

- **PR** (milestone M6), which follows the shown chat's branch and pull request through the Forge layer, with Open
  PR and the PR and checks banner over the transcript (see [The PR pane](#the-pr-pane)).
- **Preview**, the session's browser tab ([ade-browser.md](ade-browser.md)).
- **History**, every prompt and artifact of the shown session or of all sessions, which takes the transcript to a
  prompt ([ade-history.md](ade-history.md)).
- **Git**, the read-only state of the shown session's repository (see [Git](#git)).
- **Debug**, the debug sessions of the folder the shown chat works in, with their stack, variables, console and
  breakpoints ([ade-debugger.md](ade-debugger.md) §2e); empty, it offers Debug Tests and Debug App, and Apply Code
  Changes shows while a Java session has edits it did not take (§2h). It is the eleventh pane and has no chord: the
  digits end at Git's `Ctrl+Alt+0`. The Run pane's failed tests and run configurations have Debug, which shows it
  (§2f). Breakpoints are set from the Files viewer's gutter (`AdeViewerBreakpoints`, a column of `AdeViewerGutter`
  after the line numbers): a click, or `debug.toggleBreakpoint` on the caret's line while the viewer has the focus,
  toggles one in the app's one store, and the paused line gets the IDE's arrow (§2c, phase 5).

The visual design is in [ade-ui-design.md](ade-ui-design.md) (Layout, Keyboard).

## The rail and each session's pane (P7)

P7 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), "A side pane that earns its space", on top of
everything below. Decision D3: the side pane never opens by itself; a badge on the rail says there is something to
see.

![The rail with the pane closed: Diff, Plan, Run and Problems badges, light](images/ade-redesign-2026-12-12/p7-rail-closed-light.png)

![The same, dark](images/ade-redesign-2026-12-12/p7-rail-closed-dark.png)

**Closed by default.** `AdeController` builds the window with the column out of the split, whatever `paneVisible`
says, and the transcript takes the width. The ADE UI/UX review's V5 (the first session shown in a window with no saved
state opened the Diff pane) is gone, and nothing else opens the pane on agent activity: a file change, a tool call or
a turn's end only changes a badge. What opens it: a rail button, a `tool.ade*` chord or menu row, a row's PR icon, the
header's Review, a file link in the transcript, Run's Open, the PR banner, and the agent's own `show_pane` tool (an
explicit request, which its permission rules govern).

**Each session's pane.** `AdePanes` tells the window when it follows another session (`Panes.setOnSession`, by record
id, never for none). `AdeController.sessionShown` keeps the session left (`AdeWindowState.rememberPane`: which pane,
open or closed, its width) and shows the new one's as it was left: open on its pane at its width, or closed. A
session the window has no memory of starts closed, except the window's first, which keeps what the user opened before
any session showed. A chat that goes from its preview to open, or through the empty state for a moment while another
shows, is the same id and changes nothing. With the split view open, the focused side's session decides, as the panes
follow it.

`ade-state.json` keeps them in `sessionPanes` (schema 6, additive), at most 500, the oldest dropped. A file an older
build wrote (no `sessionPanes`) gives the chat it kept (`splitChats[0]`) the window's `pane`, `paneVisible` and
`paneWidth`, so a pane left open stays open. `pane`, `paneVisible` and `paneWidth` are still written, for an older
build, from the shown session's.

**Overlay when narrow.** Below `AdeWindowState.OVERLAY_BELOW` (1,100 px, scaled by the UI zoom) the column is not
put in the split: it goes into a `StackPane` over it (`.ade-pane-overlay`), aligned right, at its kept width but
leaving 48 px of the transcript, with a shadow on its edge and no scrim. Esc in the pane (with no modifier, and only
when nothing in the pane took it first), or a press anywhere outside it in the middle column, closes it; the press
still acts. The window's width listener moves an open pane between the two places as the window crosses the width,
keeping the focus. A pane laid over cannot be resized by dragging; it keeps the width it had docked. It takes no room from the
transcript, so opening the split view does not hide it (the docked pane still makes room for the two composers, M6
S2).

**The rail's badges** (`AdePaneBadges`, made by `AdePanes.railBadges()` for the window's panes):

| Pane | Badge | Source |
|---|---|---|
| Diff | Files to review, an accent pill | `AgentChangeSets.toReview()`: the files the kept turns wrote since you last kept them, from two counters per file, no text read; told by `addWatcher`, beside the chat's own `setOnChanged` listener (the header's and the Diff pane's), never in its place |
| Problems | Errors and warnings in the files this session changed, amber, red with an error | the touched files (`AdeTouchedFiles`) and the folder's diagnostics, through its services (`AdePaneHost.liveServices`, kept up by the Git badge's lease; no language server is started for it); looked for again when a turn ends |
| Run | A green dot | an `execute` tool call in progress, or the folder's windowless test run running |
| PR | A dot by the checks: green passing, amber pending, red failing, accent with none | the window's `AdePrWatch`, which follows the shown session already (`AdePaneBadges.pr`) |
| Plan | done/total, a quiet pill | the transcript's `lastPlan()` |
| Git | Conflicts, a red count; else a merge or rebase in progress, an amber dot; else commits to push, `↑N` in the accent (`↑N↓M` amber when it also has commits to pull, `↓M` quiet when it only has those); nothing when up to date, tracking no branch or detached | one `git status` through the badges' own lease on the shown session's folder (built lazily, so the lease starts nothing; a host without services has no badge), when the session is shown, when a turn or an `execute` tool call ends, and on `AdePanes.filesChanged` / a squash or merge; one at a time, a request during a reading making one more after it. Its words are the Git pane's own (`AdePaneBadges.git`, pure) |

Preview keeps its own count of errors and failed requests (B4). Each badge's words follow the pane's name and chord in
the button's tooltip and accessible name (`ade.rail.named`), never colour alone (ACC-05). A dot or one digit lies over
the icon's top-right corner; a wider pill goes under the icon (`AdePanes.badged`), so both are legible on the rail.

**Cost.** No pane is built to count: the badges follow the shown session with one transcript view, which ignores all
but tool calls, `Busy`, `Plan` and `Cleared`, and the touched-files reader the Problems pane uses. They start no service
and run no timer. The one lease is the Git badge's, on the shown session's folder, and its `git status` the one
process they start. Changes from any thread (an agent's write, a diagnostics report) are counted once
per pulse (`recountSoon`). `AdeSidePaneRailFxTest.theBadgesSayWhatEachClosedPaneHas` asserts one count for four
events in a pulse and that no pane was built. A running app the agent left in the background is not badged: only the
Run pane's scan finds it, and it runs only while the pane shows.

**Empty panes offer the next action.** Diff: "No changes yet." (`ade.diff.noChanges`). Run, with no test run: **Run
Tests** in the accent and, when the project has a configuration the ADE starts (`AdeConfigSection.startable`), **Run
App**, which starts the first one (`startFirst`); the heading's small Run Tests hides meanwhile. PR: **Open PR…** shows
only once the branch has commits ahead of its base (or before the branch is read). Preview already focused its address
and offered the running apps' addresses; Problems already said "No problems in the files this session changed";
Terminal opens a shell; Files lists the folder.

Plan and Tasks were merged in batch F6 (W19, below): one pane, `tool.adeTasks` kept.

| Test | What it covers |
| --- | --- |
| `AdeSidePaneRailFxTest` | A new window and a new session start closed (the first session no longer opens Diff); a file change badges Diff and opens nothing, a keep clears it, a write after brings it back; the Plan, Run and Problems badges, their colours and words, one count per pulse, no pane built; the PR dot's colours; the Git badge (`↑1` after a commit from the agent's shell, gone once pushed, no pane built); each session's pane and width restored on switch and saved; below 1,100 px the pane lies over, Esc and a click outside close it, it docks at 1,300 px and lies over again at 1,000; every `tool.ade*` command opens its pane; the empty Diff and Run panes |
| `AdeConfigSectionFxTest` | Run App starts the first configuration the ADE starts, in the chat's folder, and hides with none |
| `AdePrFxTest` | Open PR is offered only when the branch has commits |
| `AdeSidePanesFxTest` | An older build's `ade-state.json` (schema 5, Tasks pane open) opens the kept chat on the Plan pane |

## Moving and hiding

The user arranges the rail and the column; the window keeps it in `ade-state.json` (schema 7, additive: `railOrder`,
`railHidden`, `railVisible`, `panesLeft`) and the next window lays it out again (TABS-15). `AdeRailLayout` (pure, a
record) is the whole arrangement: every change makes a new one, `AdeController.arrangeRail` writes it into the state,
gives it to the stripe (`Panes.arrange`) and moves what moved. A change the stripe makes itself (a drag, a menu row)
reaches the window through `Panes.setOnArrange`, so there is one path.

- **Order.** A rail button drags along the rail (`AdePanes.dragAlongRail`) with the IDE stripe's feedback, the source
  dimmed and an accent line on the side it lands (`tool-stripe-button-dragging`, `tool-drop-top`/`-bottom`, TABS-17);
  a drop on the rail's empty space puts it last. The order arithmetic is the IDE's `ToolWindowDock`. Move Up and Move
  Down on the button's right-click menu, and `ade.panes.moveButtonUp`/`Down` for the pane on screen, pass the next
  button shown, never a hidden one. A pane keeps its `Ctrl+Alt+N` chord wherever its button sits: the chords belong to
  the `tool.ade*` commands, not to places. `AdeWindowState.railOrder` drops an unknown pane and puts a missing one after
  the pane before it in `PANES`, so a pane a later build adds lands at its default place.
- **Hidden buttons.** Hide from Rail on the button, a check per pane under Rail Buttons on any of the rail's menus, and
  `ade.panes.toggleRailButton` for the pane on screen. A hidden button's pane still opens by its key, Window ▸ Side
  Panes and the palette (TBAR-08), and stays open when its button goes. The echo area says how it is still reached (its
  chord, else the menu), with Undo (CONF-07). The ADE has no context-driven hide, so TABS-20 has nothing to keep apart.
- **The rail.** `ade.panes.toggleRail` (and Hide Rail on its menu) takes it out of the window, with Undo; panes still
  open by key, menu and palette. With every button hidden the rail keeps its minimum width, so its menu brings one back.
- **The edge.** `ade.panes.moveToOtherSide` (Move Side Panes to the Left/Right on the rail's menus) puts the column and
  the rail at the window's left edge and the sessions sidebar at its right: the split's items become pane, middle,
  sidebar, the rail goes in the `BorderPane`'s left, and `AdeController.dividers` mirrors the positions so each column
  keeps its width. A pane laid over a narrow window aligns left, its shadow falling right (`.ade-panes-left` on the
  window's root). The region cycle goes left to right as the columns sit.
- **Reset Layout** (`ade.panes.resetLayout`) is `AdeRailLayout.DEFAULT`: the default order, every button, the rail
  shown, on the right. Grayed on the menus when there is nothing to reset.

Window ▸ Side Panes lists the eleven panes, then Move to the Other Side, Show or Hide the Pane Rail, Show or Hide the
Open Pane's Rail Button and Reset Layout. Move Up/Down are in the palette and on the button's menu only. The edge is
one column and one rail: a pane cannot sit on a second rail, and a button dragged off the rail does nothing (two docks
at once, as the IDE's stripes, was the larger option and is not built).

| Test | What it covers |
| --- | --- |
| `AdeRailLayoutTest` | The default, hiding a button, Move Up/Down past hidden buttons and at the ends, drops, round trip |
| `AdeWindowStateTest` | The rail fields written and read back; a schema 6 file gives the default rail; a hand-edited order keeps every pane once |
| `AdeControllerLayoutTest` | Mirrored divider positions with the panes at the left |
| `AdeRailArrangeFxTest` | In the window: Hide from Rail and Undo, the Rail Buttons checks, a drop, Move Up/Down and their commands, the move to the left (columns, rail, sidebar toggle, a pane opening, the overlay), the region cycle, Hide Rail, Reset Layout, and the next window laying out what was kept |

## ADE UI/UX review 2026-12-11 (batch F6)

What the review's side-pane findings changed; the sections below describe the panes as they were built, with these
on top.

| Finding | What changed | Where |
| --- | --- | --- |
| W19 | Tasks is no pane of its own: its lists are the Plan pane's **Earlier task lists**, folded under the current list (the lists of the turns before the current one). `tool.adeTasks` stays, with no key, and shows the Plan pane; a saved `"pane": "tasks"` opens on Plan (`AdeWindowState.OLD_TASKS_PANE`). The Plan pane forwards its events to `AdeTasksPane`, so one transcript view serves both (viewCount 1). | `AdePlanPane`, `AdeTasksPane`, `AdeWindowState`, `AdeController` |
| W20 | Stripe and keys in one order: Diff 1, Plan 2, Terminal 3, Files 4, Run 5, Problems 6, PR 7, Preview 8, in all nine keymaps (History 9 and Git 0 came later, [ade-history.md](ade-history.md)). | `AdeWindowState.PANES`, keymaps |
| W21 | A hide button (×) on the column's title row, named with the pane's key. A pane's key focuses the pane when it shows but the focus is elsewhere, and hides it only from inside it. The stripe button of the pane shown hides the column. | `AdePanes`, `AdeController.togglePane`/`hidePane` |
| W22 | The Diff pane names an agent file by its path in the folder (`AdeReviewed.key`), as the Branch scope does; the label cuts at the front and its tooltip is the whole path. | `AdeDiffPane` |
| W23 | K and U on a file row act on every hunk of the file (`AdeHunks.applyAll`/`revertAll`, last hunk first); the file row has Keep and Undo; each button's tooltip names its key; **Diff: Keep All** (`ade.diff.keepAll`) in the row menu. | `AdeDiffPane`, `AdeHunks` |
| W24 | One **Ask the Agent** (`ade.pane.askAgent`) on a failed test, a problem and a failed check drafts a prompt (`AdeAskAgent`; a check's goes through `AdePr.fixChecksPrompt` with that check's log) in the shown session's composer and never sends it (`AdeSessions.draftFromPane`). The Run pane has **Run Tests** (`TestRunTracker.run(null, 0, false)` off the FX thread, its refusal shown under the heading). | `AdeAskAgent`, `AdeRunTestPane`, `AdeProblemsPane`, `AdePrPane` |
| W25 | The Problems summary names the language servers that run for the folder (`LspManager.runningServerIds`, by `LspServerRegistry.displayNameFor`), else the sources the problems name; with neither it says no server checks the files here, instead of "No problems". | `AdeProblemsPane` |
| W26 | Files has a filter field and **Changed only**: either lists the matching files flat, by path. A filter walks the folder off the FX thread (`ProjectWalk`, gitignore applied, at most 500 matches, a walk for an older filter cancelled); Changed only reads the touched files. | `AdeFilesPane` |
| W27 | PR: Enter (or a double-click) on a check opens its log; **Open in Browser** opens the pull request; Open in IDE shows only with a pull request; Open PR's question has **Open as a draft**. | `AdePrPane`, `AdeOpenPr` |
| W28 | Preview: **Open in Your Browser** (`ade.preview.openInBrowser`) in the address row. Run's Open on an app shows it in the Preview pane, through the window's `tool.adePreview`, else the system browser. | `AdePreviewPane`, `AdeRunningSection`, `AdePanes.openInPreview` |
| V9 | No empty lists: Plan hides its list and comment field with nothing to show; Run hides its list with no run; Problems with no problem. | the panes |
| C24 | The Plan comment field: Enter sends, Shift+Enter starts a new line, as the composer; the Send button's tooltip says so. | `AdePlanPane` |

| Class | Package | What it is |
| --- | --- | --- |
| `AdeWindow.Panes` | `com.editora.ui` | The window's view of the panes: the column, the stripe, which pane is on screen, focus |
| `AdePanes` | `com.editora.ui` | Implements `Panes`: builds panes on first show, has only the pane on screen follow the chat |
| `AdePane` | `com.editora.ui` | One pane: its view, `follow(model)`, `focus()` |
| `AdePlanPane` | `com.editora.ui` | The shown chat's current plan, live |
| `AdeTasksPane` | `com.editora.ui` | The shown chat's task lists, newest first |
| `AdeDiffPane` | `com.editora.ui` | The shown chat's changes, file by file and hunk by hunk, with Keep and Undo per hunk |
| `AdeHunks` | `com.editora.ui` | Pure: a file's hunks, and what Keep and Undo of one hunk make of its text |
| `AdePanes.Later` | `com.editora.ui` | The placeholder a pane shows when it was built without its parts (tests) |
| `AdePrPane` | `com.editora.ui` | The shown chat's branch, or its pull request: state, checks, review comments |
| `AdePrWatch` | `com.editora.ui` | The shown chat's branch and pull request, polled while shown; the pane's and the banner's source |
| `AdePrBanner` | `com.editora.ui` | The thin PR and checks banner over the transcript, with Fix checks |
| `AdeOpenPr` | `com.editora.ui` | Open PR: asks, pushes, creates, writes the number on the catalog record |
| `AdePr` | `com.editora.ui` | Pure: the branch, forge and status records, the draft, the Fix checks prompt, the poll schedule |
| `AdePrHost` | `com.editora.ui` | What the PR parts need from git and the Forge layer; tests hand in a fake forge |
| `AdePrServices` | `com.editora.ui` | The app's `AdePrHost`: git, the folder's `GitService` for the push, a `GitHubService` per forge |
| `AdeReviewed` | `com.editora.ui` | Pure: a file's key and text fingerprint for Mark as reviewed, and when a mark is stale |
| `AdeReviewComments` | `com.editora.ui` | Pure: which review comments wait to be sent, and the one prompt that sends them |
| `AdeReviewThreads` | `com.editora.ui` | The review comments of a chat's repository, read off the FX thread from the IDE's review store |
| `AdeFolderPane` | `com.editora.ui` | The base of the four folder panes: head line, Open in IDE, coalesced redraws |
| `AdePaneHost` | `com.editora.ui` | What the folder panes need from the app: leases, the IDE window on a folder, shells |
| `AdePaneServices` | `com.editora.ui` | The app's `AdePaneHost` |
| `AdeTouchedFiles` | `com.editora.ui` | The files a chat's agent touched, read from its transcript |
| `AdeTerminalPane` | `com.editora.ui` | A terminal per chat folder, made of the IDE's `TerminalPanel` |
| `AdeFilesPane` | `com.editora.ui` | A read-only tree of the folder and a read-only viewer |
| `AdeRunTestPane` | `com.editora.ui` | The Run pane: the apps that run from the folder, then its last test run, live |
| `AdeRunningSection` | `com.editora.ui` | The Run pane's Running section: its rows, Open, Show Log, Restart and Stop, and the scan loop |
| `AdeSourceChanges` | `com.editora.ui` | How many source files changed since each running app started |
| `AdeReloaders` | `com.editora.ui` | Pure: which programs take a changed source by themselves, by their command line |
| `AdeRunLog` | `com.editora.ui` | An agent-started app's output under its row (T9 of `ade-ide-tools.md`): the tail, followed, filtered by level, frames linked, Ask the Agent |
| `AdeRunLogLines` | `com.editora.ui` | Pure: each output line's level, the Java or Python trace it belongs to, the source location it names; finding that file in the folder |
| `AdeRunningApps` | `com.editora.ui` | Pure: the scan and the IDE's runs merged by process id, and where each came from |
| `AdeAppLabels` | `com.editora.ui` | Pure: a short name from a command line, and the chat's shell command that started a process |
| `ListeningScan` | `com.editora.process` | The processes listening on a TCP port in a folder: `ProcListeningScan` (Linux), `LsofListeningScan` (macOS), `NetstatListeningScan` (Windows) |
| `ListeningParsers` | `com.editora.process` | Pure: `/proc/net/tcp`, `lsof -F` and `netstat -ano` output |
| `AdeProblemsPane` | `com.editora.ui` | Diagnostics of the files the chat touched |

`AdeSessions` (the window's `Content`) owns the `AdePanes` and gives it to the window through `Content.panes()`.
Only `AdeWindows` references `com.editora.ade` from classes the IDE loads; `AdePanes` is built by `AdeSessions`, so it
is loaded only when an ADE window opens (`AdeClassesNotLoadedTest`).

## Who decides what

- **The window decides which pane shows.** `AdeController` registers one command per pane, `tool.ade<Pane>`:
  `tool.adeDiff`, `tool.adePlan`, `tool.adeTerminal`, `tool.adeFiles`, `tool.adeRunTest`,
  `tool.adeProblems`, `tool.adePr`, `tool.adePreview`, and `tool.adeTasks`, which shows Plan (TABS-13; the Preview pane is
  [ade-browser.md](ade-browser.md#as-built-b2)'s). Running a pane's command shows that pane and moves the focus into it.
  Running it again while that pane shows and has the focus hides the column, and the focus goes back to the
  transcript column (TABS-19); while it shows without the focus, it moves the focus into it (W21). Each session's pane,
  open or closed, and its width are kept in `ade-state.json` (`sessionPanes`, schema 6), so a session shows its pane
  the way it was left (TABS-15; P7, above).
- **The sessions decide which chat the panes follow.** `AdeSessions` calls `AdePanes.followChat(context)` with the shown
  chat when it shows one, and `follow(null)` when it shows a closed chat, the empty state, or the window closes. An
  `AdePane.Context` is the chat's `TranscriptModel` plus what a pane may need beyond it: the folder it works in (its
  worktree, else its project), its `AgentSession` and its `SessionRecord`. Plan and Tasks use only the transcript; the
  folder panes use the transcript and the folder; the Diff pane uses all of it.
- **Only the pane on screen listens.** `AdePanes` passes the model on to the pane on screen and nothing else. When the
  pane changes, the old pane gets `follow(null)` and the new one `follow(model)`. When the column hides, the pane gets
  `follow(null)`. `follow` detaches the pane from the model it had before it attaches to the new one, so a chat that is
  no longer shown cannot update a pane.
- **An unopened chat's preview** (the card with Open) gives the panes its folder and record, with an empty transcript
  and no session (`AdePane.Context.preview()`). Files, Run, Problems and the Diff pane's Git scopes show that
  folder. Plan, Tasks and Terminal say to open the session to see its plan and task lists or use a terminal
  (`ade.pane.unopened`, `ade.terminalPane.preview`; they said "No session is open" over a preview that shows, ADE review
  2026-12-10 U14), and the Diff pane's agent scopes say so too (`ade.diff.preview`). A preview has no
  run, and a terminal started there would end once another chat shows, since the pane keeps only the live chats'
  folders' terminals (M6 Windows smoke W4).
- **No chat shown** (first launch, or every chat archived): each pane shows its one empty-state sentence and nothing
  else. The folder panes hide their head, list or tree; the Diff pane hides its scope switch and its row of turn box,
  summary, Send Comments and Refresh (U11: an empty switch and a grayed Send over nothing read as broken). They come
  back with a chat.

## The stripe and the menu

The stripe sits at the window's right edge (or its left, see [Moving and hiding](#moving-and-hiding)), outside the
split, so it stays when the column hides. It reuses the IDE's
`tool-stripe` styles. Each button:

- shows the pane's icon, and is marked `:open` while its pane shows;
- is named by the pane's title plus its command's chord when the keymap has one, as tooltip and accessible text
  (TBAR-01, TBAR-12);
- stays out of Tab (TBAR-02);
- runs the pane's command through the window's registry, so a press does exactly what the command does;
- has a right-click menu (TBAR-12) with one row, the same command: Show while the pane is hidden, Hide while it
  shows;
- carries a small spinner (TABS-22) while its pane has work under way: the Diff pane while it reads the changes
  (it says Reading the changes… while its list is empty), Run while a test run is going. A pane says so through
  `AdePane.busy()`; the other panes are never busy.

The names, chords and the column heading are built again when the keymap changes (`AdeController.settingsApplied`).

Window ▸ Side Panes lists the same ten commands, each row titled with its pane's name (TBAR-08, MENU-01). The ADE's
Command Palette lists them too, as **Side Pane: …** rows with their chords.

**Chords.** Every keymap gives the panes Ctrl+Alt+1…9 and 0 for the tenth, Git (`⌘⌥1`…`⌘⌥9`, `⌘⌥0` on a Mac,
`C-M-1`…`C-M-9`, `C-M-0` in Emacs), with the
other ADE commands in each keymap file; Debug, the eleventh, has none. The panes are also reached through the menu, the stripe and the region cycle.

## Right-click menus and Copy

Both lists have a right-click menu (MENU-05), opened by Shift+F10 or the Menu key too (`RowMenus.install`). Each row
is a command that `AdePanes.register` adds to the window's registry. A command acts only while its pane shows:

| Command | Pane | Copies |
| --- | --- | --- |
| `ade.plan.copyTask` | Plan | The selected task, as a Markdown checklist line. The keymap's Copy chord does the same. |
| `ade.plan.copyPlan` | Plan | The whole plan, as a Markdown checklist |
| `ade.tasks.copyList` | Plan (Earlier task lists) | The selected task list's head line, then its tasks as a checklist. The keymap's Copy chord does the same. |

A done task is `- [x]`, any other `- [ ]`. "In progress" and the priority follow in parentheses. With no row
selected, a row is grayed with the reason (KBD-04).

## Keyboard and accessibility

- **Region cycle.** The ADE registers `window.other` and `window.otherReverse` (Alt+PgDn / Alt+PgUp in CUA, `C-x o` in
  Emacs). They move the focus sidebar → transcript column → side pane and back, skipping a hidden column or sidebar
  (ACC-06). The cycle into the pane calls `Panes.focus()`, which focuses the pane's list.
- **Names.** The column's accessible text is the pane's title. Each list has an accessible name ("Plan tasks", "Task
  lists, newest first"), and each row's accessible text says it in words (see below).
- **Lists.** Plan and Tasks are `ListView`s, so they take the focus, the arrow keys move through the rows, and a
  screen reader reads each row. Rows wrap to the column's width instead of scrolling sideways.
- **Placeholders.** A pane that arrives later has one focusable line of text, so the region cycle and a screen reader
  can reach it and read why it is empty.

## The Plan pane

It shows the shown chat's current plan, from the model's `TranscriptEvent.Plan` state. This is the same data as the
task list pinned over the ADE transcript (`AdeTurnCards`, [ade-transcript.md](ade-transcript.md)) and the IDE
panel's plan box.

- **Head line.** "2 of 5 done" and a progress bar. It updates on every plan the agent sends.
- **Rows.** Each row has a status glyph, the task, and a priority pill:
  - The glyph has its own shape for each status: ☐ to do, ◐ in progress, ☑ done (`AgentPanel.glyphFor`). It also
    carries the status's colour class (`plan-entry-*`), so colour is never the only signal (ACC-05).
  - The priority pill shows the agent's priority (High, Medium, Low) as a word in a neutral pill, never as a colour
    alone. It only shows when the agent sent a priority. `AcpJson.PlanEntry` now carries the ACP `priority` field. It is
    empty when the agent sent none, and the two-argument constructor keeps old callers working.
  - The row's accessible text is "In progress: Fix the test", or with a priority "To do: Run it ten times, High
    priority".
- **A plan is its turn's**, as in the transcript. A new prompt empties the pane until the agent sends that turn's plan.
- **Empty states.** "No plan in this turn" when the chat has no plan, and "No session is open" when no chat is shown.
- At most `AgentPanel.MAX_PLAN_ENTRIES` (100) rows, as the panel shows.
- **The plan waiting for approval.** While a plan waits (a permission request such as Claude Code's `ExitPlanMode`,
  or a plan mode's `PlanWait`; see Plan actions in [ade-transcript.md](ade-transcript.md)), its text shows over the
  tasks, whole, in a read-only text area: "The plan the agent asks you to approve". Such an agent sends its plan as
  text, often with no task list, so this is what the plan card's **Open plan** shows. Rejected, left or ended
  unanswered, it goes. Approved (`PlanAnswered` with `IMPLEMENT` or `APPROVE`), it stays under "Approved plan, turn
  N" while the next turns carry it out, until another plan waits or the chat is cleared (B5, decision 2).
- **Selection.** A plan update replaces the rows, and the task selected stays selected, found by its text, so a comment
  being written goes to the task it was about (T9).
- **Decisions** (H9). Under the comment field, `AdeDecisionsView` lists the session's Decisions
  ([ade-sessions.md](ade-sessions.md), "Decisions"): "Decisions (n)", then a row each with its kind (Answered, Plan
  approved, Plan rejected, Always allowed, Refused, Pinned), its words and × to remove it. It follows the chat by id
  (a preview's too: they are read from its file) and listens to `AdeDecisions` for changes; it hides while empty.
- **Drafts.** A comment being written is kept per chat (weakly, by its `TranscriptModel`) when the pane follows another
  chat, and comes back with it (round 2, K3).
- **Comments go to the agent.** Under the tasks, a field takes a comment on the plan; **Send to agent** (or
  Ctrl+Enter, Cmd+Enter on macOS) sends it to the shown chat's agent as a prompt: "A comment on your plan: …", or,
  with a task selected, "A comment on the task "Fix the bug" of your plan: …". While a turn runs the comment is held
  and sent as the turn ends (`AdeChatActions.sendAfterTurn`), and the pane says "Sends when the agent's turn ends". Send
  is disabled with nothing written or no chat shown. `AdePanes.setPlanComments` is where comments go; `AdeSessions`
  sets it.

## The Tasks pane and its data source

It lists every task list the shown chat's agent has sent in this session, newest first. Each row has:

- when the list arrived: the time alone today, otherwise the date and time;
- how far it got:
  - ◐ **Working**: the turn still runs;
  - ☑ **Finished**: every task done;
  - ◌ **Stopped**: the turn ended with tasks left;
- "N of M done", with a progress bar;
- the first eight tasks with their glyphs, then "and N more".

**The data source.** ACP sends the whole plan again on every change, and the model keeps the plan as *state*, so only
the latest one is replayed to a view that attaches. The transcript's entries hold no plans. The Tasks pane cannot
listen while it is hidden (see Performance below), so the history has to be kept somewhere the pane can read when it
shows. The simplest such place is the model itself: `TranscriptModel.plans()`.

- **One run per turn.** A turn is counted by `UserPrompt`, like the model's existing rule that a prompt drops the last
  plan. Each `TranscriptModel.PlanRun` is the plan as it last stood in its turn. It has the turn number, the time its
  first version arrived (`arrived`), and the time of its last change (`updated`). Plan updates within a turn change
  that turn's run in place. They are the same task list moving on, not new lists. An empty plan ("none") is not a list
  and is not kept.
- **Bounded.** The model keeps at most `TranscriptModel.MAX_PLANS` (100) runs, dropping the oldest. `clear()` (a new
  chat in the same model) empties them, as it empties the entries.
- **Clock.** `TranscriptModel(InstantSource)` times the runs, so tests are deterministic. The no-argument constructor
  uses the system clock.
- **A resumed chat.** When an agent replays an old session's updates as it resumes, those plans are timed when they
  are replayed, not when they were first sent. The model never had the original times.

On `follow(model)` the Tasks pane attaches to the model, ignores the replayed events, and reads `plans()` once, in one
list change. After that, a `Plan` event moves the newest run to the top. If the newest row is the same turn, it is
replaced in place; otherwise a new row is added on top, and the oldest is dropped past the bound. `Busy` refreshes the
visible rows, because the newest row's Working/Stopped state follows the turn. `Cleared` empties the list.

## The Diff pane

The Diff pane shows what the shown chat changed. The IDE's scope switch (`ReviewScopeBar`, the segments of the AI
Agent panel's review) has the pane's top row to itself, so all four segments are drawn whole at the default pane
width (M6 smoke S4). Where the segments do not fit (the split view holds the pane at its 280 px minimum), the switch
is one menu button instead, which says the scope shown and lists the scopes offered (Linux re-check 2026-12-10, N3);
it goes back to the segments once they fit. The row under it holds the turn box, the summary, **Go to File**
(while two files or more are listed), **Send Comments**, **Open review** (review mode, below) and Refresh. Branch and
Uncommitted show only when the chat has them; Since review and Last turn are always there, grayed until the chat has
a turn:

- **Branch** (first, for a chat in a worktree of its own): the worktree against where its branch left its base,
  committed and uncommitted (`GitService.workingChanges` with `ChangesBase(base, true, true)`, the merge-base). New
  files count. A tracked file whose text the base's tip already has is left out (`skipLanded`): after a squash or a
  cherry-pick into the base, the merge-base does not move, but what went back is not listed again (M6 smoke S12). A binary or too-long file gets a note, not hunks. So does a change at the end of a file with no final line
  end, which the pane cannot apply Keep or Undo to: Enter on the file opens it in the IDE (round-2 review D3).
- **Uncommitted** (for a chat whose folder is in a Git repository): the folder's changes against `HEAD`, staged or
  not, new files included.
- **Since review**: what the chat's agent wrote that you have not kept, every turn together, from the chat's own change
  sets (`AgentChangeSets.sinceReview`, [ade-worktrees.md](ade-worktrees.md#change-sets-per-chat)). A file put back or
  kept whole leaves the list.
- **Last turn**: the same, for the files one turn wrote. With two or more turns, a box beside the switch picks the
  turn, newest first. A turn summary's **Review** opens the pane on its turn.

A chat shown in the pane starts on its first scope. A reading of a scope keeps the scope while turns end.

When the agent scopes have nothing to show, the pane says why: "This chat has no project folder, so there is nothing
to diff." for a chat with no folder (`ade.diff.noFolder`), the preview's sentence for an unopened chat, and "This
session keeps no agent changes." only for a session that has none.

Each file gets a head row (its name, `+N −M`, which turns wrote it, "new" or "deleted") and one row per hunk. A hunk
row reuses the AI Agent panel's diff lines (`AgentDiffView.text`, the `agent-diff-line` styles): context, removed and
added lines, at most 120 a hunk, then a count. The pane lists at most 500 hunks and says how many more there are.

### Going from file to file

A long diff was only scrolled through (adl, 2026-12-14). **Go to File** (`F` in the list, its button, **Diff: Go to
File…**) lists the files in a picker (`QuickOpen`): the file's name, then its folder, `+N −M`, what its head row says
and whether it is reviewed, with the state glyph of review mode's files column. Typing narrows it by a part of the
path. It opens on the selected row's file; moving in it shows that file in the diff, Enter stays there and Esc puts
the selection back. **Alt+Shift+↓ / Alt+Shift+↑** (**Diff: Next File**, **Diff: Previous File**) go to the next /
previous file's head, wrapping; from a hunk, previous goes to its own file's head first. The list claims both chords
from the keymap (`KeyDispatcher.CLAIMED_KEYS`), as it does Alt+↓ / Alt+↑: IntelliJ binds them to Move Line and VS
Code to Duplicate Line. Review mode has its files column, so its pane shows no Go to File button; `F` works there too.

Each file head that has hunks starts with a chevron that folds them under it (`←` on the head or on one of its hunks,
**Diff: Collapse or Expand File**) and shows them again (`→`). The fold is the view's only: the pane keeps every row
(`all`) and lists a `FilteredList` of it less the folded files' hunks and their own notes (`NoteRow.file`), so Keep,
Undo, Mark as Reviewed and the summary still act on and count every hunk, and Keep on a folded head keeps the whole
file. Folds are kept across readings for the chat shown and dropped for another chat. **Collapse All** / **Expand
All** (a toolbar button beside Go to File, shown with it, and the row menu) fold or show every file: folded, the list
is one row a file. Going to a file (Go to File's Enter, or a transcript link to a line) unfolds it.

### A file's history by turn

T3 of [ade-ide-tools.md](ade-ide-tools.md). **History** on a file's head row (`H` in the list, **Diff: History by
Turn**, the row menu) shows `AdeFileHistoryPanel` in the list's place: a strip of points, the diff of the two chosen
last, and **Restore This File to Here**. Only a file a turn of the chat changed gets the button (the rewind book's
`AgentRewindBook.files()`); One commit gets none. The points come from `AdeFileHistory.points` (pure): **Before the
session** (the text before the first turn that changed the file: the change sets', else the turn's start checkpoint,
else Local History's version from before it, `AdeRewind.pick`), **Turn N** for each turn that changed it (its end
checkpoint, H4, else the first later version with the hash the agent left, `AgentRewindBook.Mark.after`), **Changed
outside** for each version after a turn that differs from the point before it (a Local History copy saved while no
turn ran, at most 50, or the next turn's text before it), and **Now**. Clicking a point makes it the one chosen last
and the one chosen before the other; the diff runs older to newer.

Restore puts the file back to the point chosen last while it still holds the text read as now: a Local History copy
of that text first (`REASON_RESTORE`, `AdeHistoryRecorder`), then `AgentSession.putBack` (an open buffer as one
undoable edit). The chat is not rewound; its `rewindNote` gets one line for the next prompt (decision D3). It is
refused while a turn runs, for **Now**, for a version not kept, for a point before the file existed and for a file
gone. History reads only when it opens, after a restore and when a turn ends while it is open, off the FX thread
(`AdeFileHistory.read`); a hidden pane closes it.

### Keep and Undo

- **Keep** on an agent hunk takes it into what you reviewed: the file's review baseline gets that hunk
  (`AdeHunks.apply`, then `AgentChangeSets.keep`). The other hunks of the file stay to review. Keep changes no file.
- **Keep** on a branch hunk folds it as kept, for this window. It is a reading aid, not a Git change; Keep again
  unfolds it.
- **Undo** puts the hunk's old lines back in the file (`AdeHunks.revert`), through the chat's `AgentSession.putBack`:
  one undoable edit in an open buffer, or a Local History copy and a conditional write for a closed file
  ([ade-worktrees.md](ade-worktrees.md#change-sets-per-chat)). The file is read again off the FX thread first; if it
  no longer has the hunk's lines where the hunk says, nothing changes and the echo says so. A done Undo is offered
  back in the echo area (**Undo**, CONF-01).

After a Keep or an Undo the next hunk is selected, so K K K walks the list.

A list's cells are all as wide as its longest code line, so a hunk's head and a file's row are each held by an
`InViewCard`: as wide as what the list shows, and in place while the code scrolls sideways. A file's path is cut
before its buttons (`AdeDiffPane.FileHead`); where under 96 px would be left for the path and its counts, the buttons
take a second line. A commit's rows, which have no buttons, are held the same way, so a file's name and a hunk's line
number stay in view.

The turn summary's **Undo** in the ADE asks first, and its question says what the Undo does
(`ade.turn.revertConfirm`): open files become undoable edits, and closed files are written to disk with a Local
History copy taken first. It said "nothing is saved", which is the IDE's wording for a window where every file is
open (round-2 review D4). The echo after it counts the files put back (`ade.turn.reverted`, and
`ade.turn.revertedCreated` when it deleted files the turn created).

### Mark as reviewed

**R** (or the file row's **Mark as Reviewed** button) marks the selected file as reviewed: its hunks fold away, its
head row says **Reviewed**, and the summary counts it. R again, or **Not Reviewed**, unmarks it.

- The mark is stored in the chat's session record (`SessionRecord.reviewedFiles`), through the catalog's ordered write
  chain (`SessionCatalogs.run(Consumer)`), so it lasts across windows and restarts. A chat with no record
  (the IDE's) keeps its marks for the window.
- Each mark is the file's path, relative to the chat's folder, and a fingerprint of the text you reviewed
  (`AdeReviewed.fingerprint`: SHA-256 of the text with LF line ends; an open buffer's text when the chat's session
  reads one, else the disk's). A file over 16 MiB is fingerprinted by size and time.
- **A file that changes again is unreviewed.** Each reading compares the fingerprints; a stale mark is dropped from
  the record and the file's hunks show again. A file that is no longer in the list keeps its mark until it changes.
- Marks belong to the chat, not to the scope: a file marked in Branch is reviewed in Since review too, while its text
  is the same.

Marking changes no file and no Git state. Keep is still the way to take an agent hunk into the review baseline.

### Send all review comments

The **Send Comments** button at the top counts the open review comments on the chat's files, and **S** in the list (or
the command) sends them:

- The comments are the IDE's review comments (`ReviewStorage`, [subsystems/code-review.md](subsystems/code-review.md) for the
  store): every open thread with a comment on a file inside the chat's folder, read off the FX thread.
- They go to the agent as **one prompt**, through the composer (`AdeSessions.sendFromPane`), so the transcript shows
  it. One comment is sent as the IDE's own fix prompt (`ReviewCoordinator.fixPrompt`). Several start with how many
  comments on how many files, then a `# path` heading per file and a `## Line N (comment i of n)` heading per
  comment, ordered by line, each with its fix prompt and code.
- Sent comments are marked **sent**, not resolved: the count drops, and a comment that gets a reply or an edit counts
  again. Resolving stays with you, in the IDE.
- While the agent works, nothing is sent and the echo says to send when its turn ends. When the composer will not
  send (no session yet), the prompt stays in the composer.

### AI review

Round-2 UX comparison item 9 ([ade-ux-comparison-round2-2026-12-12.md](ade-ux-comparison-round2-2026-12-12.md),
after Cursor's `/agent-review`). **AI Review** in the pane's tools row (the command `ade.diff.aiReview`, **Diff: AI
Review**; review mode's wide pane has it too) runs a reviewing agent over what the pull request would hold, and its
findings land as review threads under their lines.

- **What is reviewed** (`AdeDiffPane.reviewTarget`): a worktree chat's branch against where it left its base
  (`ChangesBase(base, sinceFork, skipLanded)`, the Branch scope's reading), else the folder's uncommitted changes
  (`ChangesBase.HEAD`). A folder outside Git is not reviewed. When it is done, the pane shows that scope.
- **Who reviews** (`AdeAiReview`): a second agent of the chat's own kind, started by `AgentSession.spawnReviewer` in
  the target's folder with its own `AcpClient.Host` (`AdeAiReview.Reviewer`). It is not adopted: its updates reach no
  transcript, its cost is not the chat's, and the Claude Code CLI keeps no chat for it. It is put in the chat's model
  when it offers it.
- **Read-only, four ways.** It is put in the agent's read-only mode, else its plan mode (`readOnlyMode`); an agent that
  offers neither and whose current mode acts without asking (bypass, auto, accept edits) is not run
  (`safeWithoutReadOnly`). Every `fs/write_text_file` is refused; every permission request is answered with its
  reject option, else cancelled; the Claude Code CLI's own edit tools are refused before they write
  (`AgentSession.REVIEW_WRITES_NOTHING`). It is offered no MCP server, so Editora's edit tools are out of reach. Reads
  it asks of Editora are served from the disk, inside the folder, never an encrypted file.
- **The prompt** (`review.AiReview.prompt`, English): read-only, what is reviewed, what is worth raising (bugs, edge
  cases, security, data loss, races, leaks, error handling, performance, risky logic without a test), at most 30
  findings, one per place; the agents' findings in the folder that are still open or that you dismissed, not to raise
  again; the answer's format; then the diff, a `### path (status)` heading per file and each line that is in the file
  now led by its line number, capped at 150,000 characters (the files after are named, to be read).
- **The answer** ends with one ` ```editora-review ` block, a JSON array of `{path, line, end_line, severity,
  category, body, suggestion}` (`AiReview.parse`: the last such block, else the last ` ```json ` one; lenient about
  names and severity words). A plan-mode agent that hands its answer over as a plan to approve is heard too: the plan
  text is kept before the request is rejected. An answer with no block is a failed review, not a clean one.
- **Where findings land** (`AiReview.place`, `AdeReviewThreads.addFindings`): a path relative to the folder (an
  absolute one inside it is made relative; one that leaves it is dropped), anchored on its lines of the file as it is
  now (`ReviewAnchors.capture`, clamped), stored as an agent's thread (`ReviewAuthor.agent(<agent name>)`) with its
  severity, category and suggestion, in the IDE's store, so review mode and the IDE show it too.
- **Deduplication.** A finding is left out when an agent's thread on the same file and the same lines' text is open
  or dismissed, or when the same answer placed one there already. A resolved one may be raised again: its lines are
  still there. The echo area counts what was added, what was left out, what named no file, and the cost the agent
  reported (`usage_update`).
- **Shown under their lines.** Both panes now show the open threads under their lines (the narrow pane did not
  before). A finding's head says its severity and category; every thread has **Fix**, a finding has **Dismiss**.
  The card (and review mode's comment field) is held by an `InViewCard`: as wide as what the list shows, not as the
  hunk's longest line, and in place while the code scrolls sideways, so its buttons are always in view.
  **Fix** sends that thread alone, as its fix prompt (`ReviewCoordinator.fixPrompt`), through the composer, and marks
  it sent, as Send all review comments does. **Dismiss** sets it `DISMISSED` with no reason.
- **Cost and cancelling.** It runs only on request, one at a time per chat (the window's `AdeAiReview`, in
  `AdeDiffPane.Memory`, so a review goes on while another chat shows). While it runs, a bar under the tools shows a
  spinner, what it reads (its tool calls' titles) and **Stop**; the button reads **Stop** too. Stop cancels the turn
  and stops the agent; so does closing the window. A review longer than 20 minutes is stopped.

### Keys

In the list (TABS-17):

| Key | Does |
| --- | --- |
| K | Keep the selected hunk (a kept branch hunk: unkeep it) |
| U | Undo the selected hunk |
| R | Mark the selected file as reviewed, or to review again |
| S | Send all review comments on the chat's files |
| Alt+↓ / Alt+↑ | The next / previous hunk, wrapping at the ends |
| Enter | Open the hunk's first changed line (a file row: the file) in the IDE |
| Shift+F10, Menu | The row menu: Keep Hunk, Undo Hunk, Mark File as Reviewed, Send All Review Comments, Open in IDE |

The same actions are commands (`ade.diff.keepHunk`, `ade.diff.undoHunk`, `ade.diff.markReviewed`,
`ade.diff.sendComments`, `ade.diff.aiReview`, `ade.diff.nextHunk`, `ade.diff.previousHunk`, `ade.diff.openInIde`, `ade.diff.refresh`); each acts on the Diff pane while it shows. Like
the other ADE-only commands they have no default chord.

A hunk row's accessible text names the file, the line, what was added and removed, and the keys. A file row's names
the file, its counts, whether it is reviewed, and the R key. The Send Comments button's accessible text says how many
comments wait and names the S key.

### When it reads

The pane works only while it shows. Hidden, it is attached to no transcript and reads nothing. Shown, it reads its
scope once when it starts to follow a chat, then again 400 ms after the chat's turn ends, a tool call or a turn
summary arrives, or the transcript is cleared. Reply and thought chunks change no file and start nothing. It also
reads 400 ms after the chat's change sets say a file was written or a change kept (`AdePane.filesChanged`, from the
same `AgentChangeSets` listener that has the session header count again): a write that lands after the turn's last
event, an MCP edit or a terminal agent's write comes with no transcript event (M6 Windows smoke W3: the header showed
`+1` while the pane said the worktree had no change).

Each reading runs off the FX thread (`OffFx`, site `AdeDiffPane.read`) and is numbered. A reading that a newer one
replaced, or one for a chat that is no longer shown, is dropped when it comes back (PERF-03). Showing another chat
empties the list at once and says Reading the changes… until the new chat's reading lands, so K or U cannot act on
the old chat's hunks through the new chat's session (ADE review 2026-12-10, W3). A branch reading takes
a lease on the worktree folder's project services (`ProjectServicesRegistry.acquire(folder, "ade:diff")`) for the one
`git diff` and closes it when the answer comes.

Marks add one fingerprint per listed file to a reading, in the same off-FX pass that reads the file's text for the
hunks.

**A reading reads only what moved** (W12). The pane keeps, per chat, each file's size and modified time from the last
reading with the text, hunks and fingerprint it read then (`AdeDiffPane.Reads`). A file whose size and time are the
same is not read again. A time within 2 s of the reading is "racy", as Git calls it, and is read again next time
anyway, since a write in the same clock tick keeps it. Only a file open in the IDE is read through the FX thread
(`AgentSession.textNow`, the buffer's unsaved text); a closed file is read from disk on the reading's own thread
(`diskText`). A settle with 500 changed files used to read all 500 each time, and each through the FX thread. The comment count reads the review store once per reading, off the FX thread; the store is the IDE's, loaded
once per repository.

## Review mode (P8)

The Diff pane stays the quick glance. **Review mode** is the whole review: P8 of
[ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md) (decision D4), modelled on the
mock-up's three columns. It lays itself over the middle column, in place of the transcript, and the side pane column
closes while it shows. The sidebar stays, so another session can be picked: review mode then follows that session.
The rail stays too; a pane asked for from it (or its command) closes review mode and opens that pane.

It opens from:

- the session header's **Review** and **Session: Review Changes** (`ade.session.review`), which now toggle review
  mode (open, then back);
- a turn summary's **Review** (`ade.turn.review`), which opens it on that turn's changes, and a file chip in the turn's footer (P2) then
  selects that file in review mode's diff;
- the Diff pane's **Open review** button (an icon at the end of its tools row, named "Open review");
- the ship track's **Review** and **Committed** steps (see [ade-ui-design.md](ade-ui-design.md#the-ship-track)).

A ship track **Left behind** row (T8, [ade-ui-design.md](ade-ui-design.md#left-behind)) opens the Diff pane, not review
mode, in its Branch scope with the hunk that holds its line selected (`AdeDiffPane.reviewLine`).

Review mode and the start screen over a session (New Session, P5) share the middle column one at a time: New Session
closes review mode and shows the start screen, and Review puts a start screen over the session away before review mode
opens, so Esc from either goes back to the transcript. A file link in the transcript still shows the Diff pane on that file: a glance, not a review. **Esc** (or **Back**)
goes back to the transcript, and the side pane that was open comes back as it was. The window does not keep review
mode across a restart.

**Top row:** Back, "Review", the session's title, and the Diff pane's scope switch (Branch, Uncommitted, Since review,
Last turn and its turn box), moved up from the diff.

**One commit** (T10 of [ade-ide-tools.md](ade-ide-tools.md)): the PR pane's Enter on a commit opens review mode on what
that commit changed against its first parent (`GitService.commitChanges`; a root commit against the empty tree),
under the session's folder. It is the Diff pane's `COMMIT` scope, added for this: no segment of the switch is lit, a
line in the tools row names the commit ("Commit 1a2b3c4: Fix the parser"), and the rows are the commit's files and
hunks with no Keep, Undo, Mark as reviewed or comment buttons. Their keys say in the echo area that a commit is only
read here. Picking a segment of the switch leaves it; the record of the session changing does not.

**Left, the files:** each changed file of the scope with a glyph of its own shape for its state (`+` new, `−` deleted,
`●` changed, ACC-05), its path (cut from the left), `+N −M`, and a tick once reviewed. A filter field keeps the files
whose path holds what is typed; Esc empties it first, ↓ goes to the list. Under the list, "N files · M reviewed".
Selecting a file selects its head row in the diff and scrolls it to the top; Enter moves into the diff. A file's right-click
menu has the diff's own Mark as Reviewed and Open in IDE for it. The cells are as wide as the column, never wider, so a
long path is cut from its start and its counts stay in view.

**Centre, the diff:** a second `AdeDiffPane` made wide (`new AdeDiffPane(host, true)`), so every hunk row, Keep and
Undo per hunk, Mark as Reviewed, the keys (K, U, R, S, Alt+↓/↑, Enter) and the row menu are the Diff pane's own. On
top of that it shows:

- each line's number in the new text at the head of its gutter (a removed line has none), in the line's own text so
  a line stays one node and a wide cell costs no more than a narrow one (measured in
  [ade-ui-design.md](ade-ui-design.md#review-mode));
- **line comments**: a double-click on a line, a hunk's **Comment** button, or **C** in the list (the hunk's first
  changed line; also `ade.diff.comment`) opens one comment field under that line. **Comment** (or Ctrl+Enter, ⌘↩ on
  macOS) stores it, Esc closes it, and neither key reaches the list or review mode. The comment is a review thread of
  yours in the IDE's store (`AdeReviewThreads.add`: `ReviewThreads.start` with the line's anchor,
  `ReviewStorage.set`), so an IDE window on the same repository shows it, and it is one of the comments that wait to
  be sent. A repository whose comments are kept in the project has its `.editora/reviews.json` loaded first, so the
  file's other threads are kept;
- the open review threads with a comment on the scope's files, under the line they sit on (the anchor's line in the
  new text), in the keyboard's periwinkle wash: who wrote it, the first comment, the replies' count, and "Sent" once
  sent.

There is one unified view. A side-by-side toggle was left out: it would need a second line layout per hunk for little
gain at these widths.

**Right, the summary column:**

- **Summary**: the agent's last answer in the session, as plain text and cut at 900 characters; else the session's
  last recap; else a sentence that it has not answered yet.
- **Send N comments to the agent**: the Diff pane's Send Comments, in words (S does the same in the list). Grayed with
  none waiting.
- **Mark all reviewed** (`ade.diff.markAllReviewed`): every file listed and not reviewed yet is marked with its text as
  listed, the marks written to the record in one update. Grayed once every file is reviewed.
- **Commit message**: drafted as the header's Commit drafts it (`AdeCommit.draft`: the session's title, a blank line,
  then the start of the agent's last answer or the recap). It is yours to edit; once edited it is not written over as
  the session goes on. **Draft again** writes the draft again. No AI call is made: the agent's own last answer is the
  summary, and the IDE's AI commit message generator needs an IDE window's AI service.
- **Commit…**, **Push…**, **Open PR…**: the session's own commands, so their questions and checks are the header's.
  Commit asks with the files ticked and the column's message to edit (`AdeHeaderActions.commit(message)`,
  `AdeWaysBackFlow.commit(folder, message, …)`). Push asks, commits what is uncommitted first, then pushes. Open PR
  drafts and asks. Each button is grayed with the window's reason (`AdeSessions.unavailable`, as the menus): a turn
  running (Commit and Push), a commit or way back under way, a session in no worktree (Push), a pull request already
  open (Open PR). The first reason is written under the buttons, and each button's tooltip says its own.

The columns follow what the window may do at once: the buttons are asked again on every availability change, on a
turn starting or ending in the session, and when the pull request watch reads something new.

### What review mode shares, and what it reads

The Diff pane and review mode share one `AdeDiffPane.Memory` per window: the branch hunks folded as kept, the reviewed
marks seeded from each record, and the comments sent. A file marked or a comment sent in one is so in the other.

Review mode reads only while it shows. `AdePanes.setReview` makes it follow the chat the panes follow and hear the
same file changes and branch changes; closed, it follows nothing, so it is attached to no transcript and reads
nothing. Its readings are the Diff pane's (`OffFx`, numbered, only the files that moved). The list is a `ListView`, so
only the rows on screen are built, wide lines and comments included; the 120-line and 500-hunk caps stay.

## Following a chat's folder

The four folder panes extend `AdeFolderPane`. `AdePane.followChat(context)` has a default that calls
`follow(model, folder)` with the chat's transcript and folder, and that one has a default that follows the model alone.
So Plan, Tasks and any pane that needs no folder are unchanged, and the Diff pane overrides `followChat` for the rest of
the context. A folder pane overrides `follow(model, folder)`:

- `leave()` lets go of the chat's transcript, the folder's watchers and the lease it took;
- `enter()` takes them again for the new chat and folder, and draws.

**The head line** names the folder (its full path as tooltip and spoken text) and has an **Open in IDE** button. The
button names what it opens. It is grayed when no chat is shown. A note under it says when an IDE window has the folder
open (see Run and Problems).

**Changes from other threads** (a test result merged on the build's thread, a diagnostic report) go through
`refreshSoon()`. It queues one `Platform.runLater` however many changes come before it runs. A refresh queued before
a chat switch draws the folder shown when it runs; it used to be dropped, along with any change heard in between, so
the new chat could miss its first update (ADE review 2026-12-10, K2).

**Settings.** `AdePanes.settingsApplied()` passes a settings change on to every pane built (`AdePane.settingsApplied`).
The Terminal pane applies the terminal settings and the theme's palette to each terminal it keeps (T7).

**The folder's services.** Run and Problems take a lease from the app's `ProjectServicesRegistry` while they
show a folder, and close it when they leave it. A lease builds no part (decision 7 of the M2 design). The pane reads
`testsIfBuilt()` and `diagnostics()`, and never starts a language server or a build.

**Two small additions to M2's services**, so a pane can listen instead of polling:

- `ProjectServices.watchTests(onChange)` hears a test run start, get results and end. It works before the runs are
  built, and hears them being built. `TestRunTracker.read(reader)` reads the last run under the tracker's lock.
- `ProjectDiagnostics.watch(onChange)` hears every report.

Both return a handle that removes the watcher. A watcher only notes the change, because it may run on the build's
thread under the tracker's lock.

**The IDE window on a folder.** `WindowManager.inIdeOn(folder, then)` shows the IDE window on the folder, as Show IDE
window does (`showIde`): it opens one when none is open and Projects are on. Then it hands the window to `then`. With
Projects off, it uses the IDE window used last, else the no-project window. `AdePaneServices` uses it:

- to open a file at a line (`openAndNavigate`);
- to show a tool window (`toolWindows.open(…, true)`): Terminal, Test Results, Problems, or Project.

`WindowManager.ideWindowOn(folder)` says whether a window has the folder as its project.

### Terminal

A terminal in the shown chat's folder. It is the IDE's own Terminal tool window content, `TerminalPanel`, so tabs, the
"+" for another shell, Find, links, Copy/Paste and the keyboard rules are the same.

- **One per folder, kept while a chat lives there.** The pane keeps a `TerminalPanel` per folder. Switching to another
  chat shows that folder's terminal; switching back finds the first shell as it was. When a chat is archived or
  deleted, `AdeSessions` calls `AdePanes.chatsChanged()`, and the pane ends the shells of every folder no live chat
  works in (`retain`). Closing the window ends them all. Before any of these ends a program still running, the window
  asks, as the IDE does (`AdePanes.busyTerminals`; see [ade-sessions.md](ade-sessions.md), Closing and archiving).
- **Shells.** `TerminalCoordinator.shellIn` is the IDE's shell start with the window's parts handed in. A folder on
  another machine (SSH, a container, WSL) gets its shell there, as in the IDE. A local folder gets the login shell,
  with the shell-integration scripts when Settings has them on. The font, cursor, scrollback, theme and the other
  terminal settings are the IDE's, read when the terminal is made.
- **The keyboard.** A focused terminal keeps every key but the commands it lets through (`TerminalKeys`). The ADE adds
  `window.other` and `window.otherReverse` to that list, so the region cycle (Alt+PgDn / Alt+PgUp) leaves a terminal.
  It also passes the window's own commands on any chord, shell chords included (U8, `AdeTerminalPane.PASS_THROUGH`,
  `TerminalPanel.setPassThrough`): `tool.ade*` (the side panes), `ade.*` (Go to Session, Toggle Split View, the cards),
  the three permission answers, and the chat commands the ADE shares with the IDE's agent panel: `agent.newSession`,
  `agent.focusChat`, `agent.toggleChats`, `agent.previousChat`, `agent.nextChat` and `agent.selectMode` (adl's
  decision on F4 of the 2026-12-11 re-check). A `-` entry in Settings → Terminal → Commands that reach Editora keeps a command id,
  a prefix ending in `*`, or a chord with the shell (`-ade.*`, `-C-M-x`); it never keeps the terminal's own commands,
  the way out. No new setting: a second list would have needed a config schema bump. The IDE's Terminal keeps its
  rule, since none of these are its commands.
  Shift+Escape (`terminal.focusEditor`) always leaves it. In the ADE it moves the focus to the transcript, which is also
  the way out in the Emacs keymap, where `C-x` is the shell's.
- **Open in IDE** shows the Terminal tool window of the IDE window on the folder. That is the IDE's own terminal, not
  this one: a shell cannot move between windows.
- A link clicked in the terminal opens the file in the IDE window on the folder, or the URL in the browser.
- **Attach Selection to Prompt** (G12; `ade.terminal.attachSelection`, in the terminal's right-click menu through
  `TerminalPanel.setMenuExtras`, and in the palette). `TerminalView.promptText` gives the selection, else the last
  command with its output: from the row of the last OSC 133 `C` mark's command (its `B`, else `A` mark) down to the next
  `D`/`A` mark or the cursor; with no marks, the screen. It is read under the buffer lock off the FX thread
  (`underLockSoon`). `AgentMention.terminal` makes a `TERMINAL` chip, "Terminal: <first line>", whose text is a fenced
  `console` block (the fence longer than any in the text) after a line naming the tab and folder; it goes with the
  prompt as an `editora:terminal` attachment, capped as the other attachments are. With no terminal or nothing to take,
  the echo area says so.
- **The agent reads it** (G12) with the MCP tool `terminal_read` {lines?: 1–400, default 100; tab?}, listed only for an
  ADE chat's agent (its relay's chat token), and read-only (`readOnlyHint`). `McpTerminals` holds the window's reader
  (`AdeTerminalReads`, installed by `AdeSessions`): the chat's folder (its worktree, else its project), that folder's
  terminal tabs (`AdePanes.terminalTabs`, on the FX thread), and the last lines of the active tab or the one named
  (`TerminalView.tailText`, off the FX thread), passed through `SecretRedactor` (the shell's environment values and the
  known token shapes). It refuses with the reason when the folder has no terminal open here, or the tab is not one of
  its tabs. **No tool types into the user's terminal** (decision, G12): the agent has its own shell for commands; typing
  into the user's shell would be a later feature that asks first each time.

### Files

A read-only tree of the folder over a read-only viewer of the file selected in it.

- **The tree** reads a folder's entries the first time it is expanded, off the FX thread, folders first, by name. It
  leaves out `.git` and lists at most 2,000 entries per folder, saying how many it left out. A first listing, or a
  refresh that moves many rows, sets a folder's rows in one change; a refresh that adds or removes at most 32 rows
  changes only those (`AdeFilesPane.few`). A 2,000-entry folder took 2,000 single inserts chosen by an O(n²) diff
  (T8). The rows that stay are the same items, so the selected file stays selected and the viewer is not read again.
- **Touched files.** `AdeTouchedFiles` reads the transcript for the files the agent touched:
  - every path of a tool call of kind `edit`, `delete` or `move` (its locations and its diffs);
  - every file of a turn's summary.

  A touched file is marked ✎ and its spoken text adds "changed by the agent". A folder that holds one is marked •
  ("folder with changed files"). The marks also carry a colour class (`ade-file-touched`, `ade-dir-touched`), so colour
  is never the only signal (ACC-05). The head says how many files the agent changed, and wraps rather than being cut
  off at the pane's width.
- **Rewind.** `AdeTouchedFiles` keeps the turns that touched each file. A Rewind to here (`Rewound`) drops the rewound
  turns, so a file only they touched loses its ✎, its folder's •, and its count in the head and in Problems; a file an
  earlier turn touched too keeps them (U14).
- **No file watcher.** When the agent touches a file that its folder's entries do not list yet, that folder is read
  again. When it touches the file the viewer shows, the viewer reads it again. Files → Refresh (`ade.files.refresh`, in
  the row menu) reads every expanded folder and the viewer again. So does showing the pane again on the same folder.
- **Icons.** Each row, in the tree and in the filter's list, wears the IDE Project tree's glyph for its type
  (`FileIcons.forProjectItem`: the folder glyph, a file's type glyph, the lock on an encrypted file of a known type),
  a folder's in the accent colour and a file's muted (`ade-folder-icon`, `ade-file-icon`). The ✎ or • mark follows
  the glyph. A cell keeps its glyph node while the next row it shows has the same glyph (`AdeFilesPane.glyphKey`),
  so scrolling builds none (adl 2026-12-11).
- **The viewer** is a read-only `CodeArea` with the editor's `editor-area` class, so it takes the editor theme's
  ground, ink and token colours (the ADE scene loads `syntax.css` and the theme's sheet, `CodeSheets`). It reads the
  file off the FX thread, up to 1 MiB, as UTF-8, and says so when the file is gone, too large or not text. With the
  read, on the same thread, the file is tokenized with the editor's TextMate grammar for its name
  (`GrammarRegistry.forFileName`, `TextMateHighlighter.compute`); a file past 160,000 characters
  (`AdeFilesPane.MAX_HIGHLIGHT_CHARS`, the Project Map card's cap), or of no bundled grammar, is shown plain, and a
  sentence of why a file is not shown is never coloured (`AdeFilesPane.Shown`). A refresh of the file shown keeps
  the caret and the scroll; another file starts at its top (adl 2026-12-11).
- **Navigation (T4 of [ade-ide-tools.md](ade-ide-tools.md)).** The viewer has line numbers (`AdeViewerGutter`, a
  list of columns the debugger's breakpoints will join) and a strip over the text: Back, the outline named by the
  symbols the caret is in, Quote, and why hover, definition and references are greyed when they are. Hover, Ctrl+click
  to the definition (in the same viewer) and references (listed under it) go to the folder's language server through a
  lease the pane takes only while it shows a file a server serves (`AdeFilesNavigation`); the file is opened on the
  folder's headless manager and closed when another shows or the pane hides. Quote (`Ctrl+L`, `ade.files.quote`) puts
  the selection in the composer as a fenced block with its path and lines, unsent.

  ![The Files pane with file icons and a coloured pom.xml, Editora Light](images/ade-files-pane/light.png)
  ![The same in Editora Dark](images/ade-files-pane/dark.png)
- **Opening.** Enter or a double-click on a file opens it in the IDE window on the folder. When the viewer shows that
  file, it opens at the viewer's caret line. On a folder, Enter expands or collapses it. Open in IDE opens the selected
  file, or the IDE window's Project tree when no file is selected.

### Run

The pane was Run / Test. Its name, its command's title (`tool.adeRunTest`, **Side Pane: Run**) and its spoken name say
Run now; the id `runTest` is kept, so a saved layout and the keymaps' chords still reach it.

#### Running

At the top, the apps that run from the chat's folder (its worktree, else its project): what the agent started from
its own shell, which Editora's test tracker never sees, what an IDE window runs there, and anything else listening on a
port from the folder. Two sources, merged by process id (`AdeRunningApps.merge`):

1. **Processes listening on a TCP port whose working directory is the folder or inside it** (`ListeningScan`), this
   user's only:
   - **Linux** (`ProcListeningScan`): the listening sockets of this user from `/proc/net/tcp` and `tcp6` (state `0A`,
     the `uid` column) come first; with none, nothing else is read. Then each `/proc/<pid>` is skipped on its owner
     (one `stat`) unless it is this user's, and on its `cwd` link unless that is in the folder. Only what is left has its
     `fd` links read (at most 4,096) for `socket:[inode]`, and its `cmdline`.
   - **macOS** (`LsofListeningScan`): `lsof -nP -a -u <user> -iTCP -sTCP:LISTEN -Fpcn`, then `lsof -a -p <pids> -d cwd
     -Fpn` for those processes only; command lines from `ProcessHandle.Info`. The codebase has no libproc binding.
   - **Windows** (`NetstatListeningScan`): `netstat -ano` (a listening row is told by its foreign address
     `0.0.0.0:0` or `[::]:0`, not by the state's word, which Windows translates). Another process's working
     directory is not cheaply readable, so a process counts as in the folder when its **command line names the folder**,
     read from `Win32_Process` through PowerShell once per process (kept with its start time). **Limit:** a server
     started with a relative path from inside the folder (`node server.js`) is not listed on Windows.
2. **The IDE's own runs** (`AdePaneHost.ideRuns`): each IDE window's Run console program
   (`RunCoordinator.runningProcess`), when it runs in the folder or the window's project is the folder. A listening
   process that is one of them, or descends from one, adds its ports to that row.

Editora's own helpers (language servers, debug adapters, watchers, agents: `ProcessRegistry` kinds) and this JVM are
never listed. Nor is what is not an app of this chat (`AdeRunningApps.notAnApp`, `inOtherWorktree`; 2026-12-11, when
about 50 such processes filled the section):

- **An agent's own program**: `claude`, `codex`, `gemini`, `opencode`, `cursor-agent`, `aider` and the ACP wrappers,
  or `node` running one of their npm packages. Each Claude Code session listens on a port of its own.
- **A language server or debug adapter Editora installed** (a path under `.editora*/plugins/dap/` or `plugins/lsp/`)
  that another Editora process runs.
- **What works in another Git worktree below the folder** (a folder whose `.git` file points into `worktrees/`, such as
  `.claude/worktrees/<name>`): another session's. A submodule is still the folder's.

The rows scroll once they fill 40 % of the pane (`AdeRunningSection.SHARE`), so the last test run below stays in view;
the keyboard reaching a row out of sight scrolls it in. The pane column clips what is taller than itself.

**Each row** has a short name from the command line (`AdeAppLabels.label`): *Spring Boot · DemoApplication* (a JVM
with Spring Boot on its class path, or forked by `mvn spring-boot:run` or `gradle bootRun`), *mvn spring-boot:run*,
*gradle bootRun*, *java -jar app.jar*, *java Main*, *node server.js*, *python -m http.server*, else the program and its
first argument. Then its ports, where it came from, and its process id, as words (ACC-05) and as the row's spoken text.

**Where it came from** (`AdeRunningApps.Source`):

- *started by the agent*: an ancestor of the process (`ProcessHandle.parent`, up to 24 levels) is an agent process
  working in the folder (`ProcessRegistry` kind `AGENT` whose root is the folder or holds it: an ACP agent, or the
  Claude Code CLI's `claude` process), or a shell command of the chat matches it. A command matches when every word of
  one of its simple commands, past the program, environment assignments and wrappers (`nohup`, `setsid`, …), is an
  argument of the process or of one of its ancestors (`./mvnw spring-boot:run` matches the JVM that `mvn` forked).
  `cd`, `echo`, `curl` and the like match nothing. The commands come from the chat's tool calls
  (`AcpJson.ToolCall.command`), at most 200, read while the pane shows.
- *from the IDE*: an IDE window's Run console runs it.
- *outside the ADE*: neither (a terminal, another tool). Agents of other chats on the same folder count as the agent:
  the process registry knows an agent by its folder, not by its chat.

**Buttons**, each named after its command with its chord (`CommandTips.name`), reached with Tab; the row's name is
reachable too (Enter opens it), and Shift+F10 or the Menu key opens the row's menu, whose rows are the same commands
(MENU-05):

| Command | What it does |
| --- | --- |
| `ade.run.openApp` | **Open**: `http://localhost:<first port>` in the system browser (`AdePaneHost.openUrl`). Hidden for an app with no port. |
| `ade.run.showAppLog` | **Log**: an IDE run's Run tool window, in front. For the agent's app, the file its command sent the output to (`> file`, `>> file`, `&> file`, `1> file`, or `tee file` in the pipeline; never `/dev/null`), shown under the app's row ([An app's output](#an-apps-output)), when the file is there. Hidden otherwise. |
| `ade.run.restartApp` | **Restart**: stops the app and starts it again ([Restart](#restart)). Hidden for an app Editora did not start. |
| `ade.run.stopApp` | **Stop**: an IDE run with that window's own Stop. Any other process only after a question ("Stop java (pid 2716091) on :8080? It wasn't started by Editora."; for an app the chat's agent started, "… The chat's agent started it."), then SIGTERM to it and its descendants, and a force after 5 s (`ProcessRegistry.stopHandleTree`). A process another user owns is never stopped (`ListeningScan.ownedByMe`). |

Each command acts on the row the keyboard is in, else the first row. With nothing running the section says so in one
sentence.

#### Changed since it started

A row says how many source files of the folder changed since its app started (*3 files changed since it started*,
`ade.running.changed`), in its spoken text too; the tooltip names the latest five. It is step 2 of what we took from
Vaadin's Dev Loop: it works for every language and claims only what was seen. It does not say the app uses those files.

- **What counts** (`AdeSourceChanges.counts`): what Git tracks or would track in the folder (`git ls-files`, as a
  hardened background command), else a walk that skips build folders; without tests, documentation, lock files, logs
  and hidden folders. A file counts when its modification time is after the start (for an app the Run pane
  started, the moment before its process was made, so a file saved while it starts counts). A deleted file Git still lists
  counts by its folder's time.
- **From when.** The ADE's own runs by the time it started them; any other process by the system's start time plus one
  second, as Linux keeps its boot time in whole seconds and a file saved just before a start would look newer.
- **For which apps.** Not one that reloads itself (`AdeReloaders`, by its command line or that of what started it, up to
  the agent): a development server, a watcher, a server of plain files. Not one under the debugger, which takes edits by
  hot code replace, and not a worktree's setup command (`IdeRun.started` is null for both).
- **Cost.** Part of the pane's scan, so off the FX thread and only while the pane shows; it reads nothing when no app
  asks for it, rests 20 times as long as the last count took, and gives up past 50,000 files.

#### Restart

An agent restarts an app the same way with `apply_changes` ([ade-apply-changes.md](ade-apply-changes.md)).

Restart is there when Editora started the app (`IdeRun.restart`), and asks nothing: the user pressed it here.

- **A run the ADE started** (`AdePaneServices.restart`): `AdeConfigRuns.end` ends it and what it started and waits until
  all of it is gone, forced after the registry's grace period, so its port is free; then the configuration starts again
  as Start does, with a new log. If something still lives after that, nothing is started and the section says so.
- **An IDE window's run** (`RunCoordinator.restartRun`): stopped as its Stop does and, once it has ended, started again:
  the configuration, when the Run pane started it there, else as the window's own Rerun. A Stop in between wins.

The section says *Restarting …* until the app's new row shows, or why it did not start. The keyboard waits on that line
when it was in the row, and goes to the new row. The chats hear of the new process as after a Start (`AdeRunNotes`), but
for an IDE run the Run pane did not start, which they were never told of.

#### An app's output

T9 of `ade-ide-tools.md`, decision D9: **Log** on an app the agent started shows the file its command
wrote under the app's row (`AdeRunLog`), with the keyboard in it, instead of opening it in the IDE window. An IDE run's
Log still brings its window's Run tool window forward, and a configuration started from the ADE still opens its log in
the IDE.

- **The tail.** The last 12 MB of the file (`LogTail.readTail`, the log viewer's `LogView.FOLLOW_CAP`) is read off
  the FX thread (`AdePaneHost.io`), then followed (`LogTailService`, a poll every 0.5 s on a thread of its own). The list
  keeps at most `FOLLOW_CAP` characters and drops the oldest lines past it. The last line shows while its line break is
  still to come and is read again whole. A rotated file (a new file under the name) or one truncated below what was read
  starts the list again from its first line and says so; a file gone for a moment is waited for.
- **Levels.** Each line's level is the log viewer's (`LogPatterns.levelOf`), and a line with none continues the record
  before it, as in the log viewer. A Java trace (an exception's line, its `at` frames, `Caused by:`, `... n more`) or a
  Python traceback (from `Traceback (most recent call last):` to the exception's line, a chained one included) is an
  error on every line, so the **Errors** filter keeps a traceback that has no level word (`AdeRunLogLines`). Errors are
  red, warnings amber, debug and trace muted; the level word is in the line too (ACC-05). **Errors**, **Warnings**
  (and errors) and **All** filter the list.
- **Frames.** A trace's line, or a warning's, that names a source location (`StackTraceLinks.parse`: Java, Python,
  Node, shell) is underlined. Double-click or Enter finds the file off the FX thread (`AdeRunLogLines.resolve`: an
  absolute path; a Java frame's class under the folder's source roots, `SourceFileFinder`; a path relative to the
  folder or a CI runner's path shortened, `RunnerPaths`; else a file of that name in the folder) and shows it in the
  **Files** pane at the line (`AdePanes.viewFile`). A file outside the folder opens in the IDE; one not found is said in
  the panel.
- **Ask the Agent** (shown when the output holds an exception) drafts the selected line's trace, else the last one, with
  the 20 lines before it, in the session's composer (`AdeAskAgent.exception`); nothing is sent. The pane's own Ask the
  Agent, Open Selected and Copy act on the output while the keyboard is in it.
- **Open in IDE** opens the file in the IDE window, as Log did before. **Close** (×) closes the panel.
- **When it follows.** Only while the panel is open and the pane shows the folder: hiding the pane or moving to
  another chat stops the follow and ends its thread (`AdeRunningSection.stop`). The section remembers the output it
  showed, so coming back from the Files pane (a frame opened there) shows it again. When the app ends its output stays,
  last in the section, titled as ended, until closed. While an output shows, the rows take up to 75 % of the pane
  (`AdeRunningSection.SHARE_WITH_LOG`).

**When it scans.** Only while the pane shows a folder, and its window shows (not hidden or minimized). Off the FX
thread (`AdePaneHost.scans`: a virtual thread in the app), one scan at a time: the next is scheduled 3 s after the last
one ended (`AdeRunningSection.EVERY`), and 0.6 s after a Stop. Hiding the pane, or moving to another chat, stops the
loop, detaches from the transcript and drops a scan still under way. Nothing of it loads on an IDE-only start
(`AdeClassesNotLoadedTest`).

#### Run configurations

Between Running and the last test run (G13, `AdeConfigSection`): the run configurations the IDE saved for the chat's
project, read from its windows' store (`<config>/projects/<id>.json`, `WorkspaceState.runConfigurations`, through
`ProjectManager.find`; `AdePaneHost.runConfigurations`) off the FX thread each time the pane shows the folder. A folder
that is no IDE project has none (run configurations belong to projects, adl 2026-10-16).

With none saved, the section offers the run the folder's project files name (`AdeConfigRuns.detect`,
`AdePaneHost.projectRun`), the first that fits:

- `mvn javafx:run` / `mvn spring-boot:run` from a pom with the JavaFX or Spring Boot Maven plugin
  (`GeneratedProject.mavenRunGoal`): kind `maven` (`AdeConfigRuns.MAVEN`), never saved, as the configuration model has
  no Maven goal kind;
- `gradle bootRun` / `gradle run` from `build.gradle(.kts)` with the Spring Boot, `application` or JavaFX plugin: kind
  `gradle` (`GRADLE`). Both run the folder's `mvnw` / `gradlew`, else the Settings Maven or Gradle command, else `mvn` /
  `gradle` (through `cmd.exe /c` on Windows);
- `package.json`'s `dev` script, else `start`, as an `npm` configuration (the lock file's package manager). `dev`
  first: Next.js's `start` (and Vite's `preview`) serve a build made first;
- Django's `manage.py runserver`, else the first of `main.py`, `app.py`, `run.py`, `server.py`
  (`AdeConfigRuns.PYTHON_MAINS`): a Flask or FastAPI app file as Run File serves it (`PythonWebApps.serve`: `python -m
  flask --app app:app run --reload`, `python -m uvicorn app:app --reload`), any other as a `python` script; the folder's
  virtual environment's Python.

Its row says the file it was found in (`ade.configs.found`), and the ADE starts it as it starts a saved configuration of
its kind. It has Debug (`AdeConfigSection.foundDebugs` = `AdeConfigRuns.debugsHere`), on the folder's own debugger, and
the Debug pane's Debug App takes it when the project saved none (`AdeDebugPane.readConfigs`):

- Python and npm as a saved configuration of the kind (`WindowlessDebugLaunches.configuration`: a relative Python target
  is the folder's, `-m flask` / `-m uvicorn` follow the reloader's child; an npm script is the package manager's `run
  <script>` under js-debug, as `NodeDebugLaunch` launches it in an IDE window);
- Maven `javafx:run` / `spring-boot:run` and a Gradle task (`AdeConfigRuns.debugsBuildRun`) through
  `WindowlessDebugLaunches.buildRun`, open IDE window or not (none debugs one): `AdeConfigRuns.startDebug` starts it as
  Start does (under Running, its log, Stop) with the app's JVM waiting (`suspend=y`) via `debugPlan`. `javafx:run` takes
  no JVM option on the command line, so `-Djavafx.executable=` names a script written beside the logs that runs `java`
  (`JAVA_HOME`'s, else the PATH's) with `-agentlib:jdwp` on a port chosen here (`javaWrapperScript`);
  `spring-boot:run` gets the agent in `-Dspring-boot.run.jvmArguments`; a Gradle task gets `--debug-jvm` and the port is
  read off the JVM's banner in the log (`bannerPort`). Once the port accepts (`JdwpAttachRetry.probe`: the agent keeps
  listening after a probe's dropped connection) and the folder's jdtls serves the build's first `src/main/java` file
  (`firstJavaSource`, else its first test file), `startAttach` attaches, as Debug Tests does; it gives up when the run
  ends first or after 10 minutes (`BUILD_RUN_DEADLINE_MS`: a first build downloads), and ending the session stops the
  run. Another Maven goal has no Debug. A JavaFX project needs it: a plain main-class launch of one fails, so the IDE's
wizards save it no configuration, and the Run pane had nothing to start. With no configuration and nothing found, the
section hides.

**Start** (`ade.run.startConfig`) starts one in the chat's folder with no IDE window (`AdeConfigRuns`): the command line
the IDE's script runner builds for it (`ShellCommand` for a shell script's shebang or interpreter, `make <target>`, the
folder's package manager's `run <script>` from its lock file, `node <file>`, the folder's `.venv`/`venv` Python, else
`python3`, for a script or `-m` module), its arguments, environment over the user's, and working folder. A path in the
project is taken to the same path in the worktree, so a worktree session runs its own copy. Both streams go to
`<config>/ade-runs/<folder hash>-<name>.log`, replaced by the next start, after the command line. The process is a Run
process of `ProcessRegistry` (the Activity view lists it, quitting ends it) and closing the window ends it.

It shows under Running with the source *started from the ADE* (`Source.ADE`, an `IdeRun` named after the
configuration): **Log** opens the log file in the IDE, and **Stop** ends it and its descendants without asking (the user
started it here), forcibly after the registry's grace period.

A configuration of a kind the ADE does not start itself (`AdeConfigRuns.ideOnly`: Java and Spring Boot, which the
language server resolves; the JVM script and compiled languages, which build first; one on a deployment, run in a
terminal, or with a before-launch step) still has **Start**: it starts in the Run console of the IDE window on the
folder (`AdePaneServices.startInIde`, `RunCoordinator.runConfig`, as that window's own Run does, with the configuration
rebased into a worktree), without bringing the window to the front. With no IDE window on the folder, one opens there
first (`WindowManager.inIdeOn`). The row says which ("starts in the IDE window on this folder" or "starts in an IDE
window, which opens"), with why; its menu adds **Show in IDE**. A Start while that console already runs something is
refused with why (`ade.configs.ideBusy`): the IDE's Run would refuse it too. The program shows under Running *from the
IDE* once it runs (`ideRuns`). Run App and the keyboard's Start with none chosen take an IDE kind only when an IDE
window is already on the folder, never opening one. A configuration that names nothing to run offers only **Show in
IDE**.

**The agent is told** (`AdeRunNotes`). Each Start that went through is an entry of its folder: its name, kind, where it
runs (with no IDE window and its log file; the IDE window's Run console; a Terminal tab) and its state, read when a
prompt is sent: *starting* (the before-launch step or build runs, or, 3 s after the start, the save before it), *running*
with its pid (a Terminal tab's has none), or *stopped*, with its exit code when known. A chat's next prompt in that
folder, typed or a side session's notes, carries a line for each entry whose state changed since that chat was last
told, under a heading, in front of the prompt as a rewind's note is, and shown under it. So the agent knows the app
runs (and not to start a second copy or stop it unasked), where its output is, and when it stopped. Each chat is told
on its own; at most 32 entries are kept per window, the oldest ended ones dropped first. The Run pane's note after a
Start says the agent hears it with the next prompt.

#### Untested changes

Between the configurations and the last test run (T2 of [ade-ide-tools.md](ade-ide-tools.md#t2-untested-changes),
`AdeUntestedSection`): the lines the session's change added that the folder's coverage report has no hits for, by
file, with the report's age; a file changed after its report is marked stale. A line button shows its hunk in the Diff
pane (`AdePanes.reviewLine`), whose gutter marks those lines (`coverage-missed`). **Ask the Agent** drafts "add tests
for these lines". It draws what the window's one `AdeUntestedWatch` read, and listens to it only while the pane
shows; the Run rail badge keeps the watch live for the session shown, so a hidden pane costs nothing more. With no
report it says which command would write one; with no added line it hides.

#### Last test run

The last test run in the folder, from the folder's windowless runs (`TestRunTracker`, M2 step 3). These are the runs
the agent starts with `run_tests` when no IDE window has the folder.

- **Live.** The pane watches the runs while it shows (`watchTests`). A run shows as it starts. Results show as they
  come, and the end shows when it comes. A run under way is drawn at most every 250 ms (`AdeRunTestPane.THROTTLE`),
  and a run equal to the one shown is not drawn again; the end of a run is drawn when the throttle allows (T13: a
  1,000-test run redrew all rows on each result).
- **Head.** How it went, as a glyph and in words: ◐ Running, ✔ Passed, ✖ Failed, with the passed, failed and skipped
  counts. A build that failed with no failing test adds its exit code. Under it, the build tool and the task.
- **Rows.** One per test, failures first, then running, passed and skipped. Each has a glyph of its own shape (◐ ✔ ✖
  ⊘) and a colour class, and its time. The spoken text is "Failed: TestShout". At most 1,000 rows. The list's name says
  so when the run has more.
- **Detail.** The selected test's failure message and stack, in a read-only text area under the list.
- **Opening.** Enter opens the selected test's source at its line in the IDE when the run named a source. Otherwise,
  and with Open in IDE, it shows the IDE window's Test Results.
- **An IDE window on the folder.** The agent's `run_tests` then goes to that window
  ([ade-m2-project-services.md](ade-m2-project-services.md) §2a), and its results show in that window's Test Results,
  not here. The pane says so in its note.

### Problems

What the language servers say about the files the shown chat's agent touched (`AdeTouchedFiles`), from the folder's
windowless diagnostics (`ProjectDiagnostics`, M2).

- **Live.** While it shows, the pane watches the transcript (a newly touched file) and the diagnostics. Each change is
  redrawn once per pulse. Each touched file's diagnostics key (its real path) is worked out once while the pane shows
  that folder (`ProjectDiagnostics.keyOf`), not on every report (L4).
- **Head.** "Errors 0, warnings 1, other 0, in the files this chat changed (1)". It says so when the chat changed no
  files, or when they have no problems; the list under it is then empty and says nothing, so the sentence is read once
  (U14).
- **Rows.** Errors first, then by file and line. Each row has the severity as a glyph of its own shape (✖ ⚠ ℹ •) and a
  colour class, the file relative to the folder and the line, and the message's first line. Its spoken text is "Error:
  src/A.java, line 3: message".
- **Opening.** Enter or a double-click opens the file at the line in the IDE window on the folder. Open in IDE shows
  that window's Problems.
- **An IDE window on the folder.** The agent's tools then go to that window, and its language servers report to its
  own Problems window. The pane says so in its note.

### Git

The repository the shown chat's folder is in, read only (`AdeGitPane`, the reading itself pure in `AdeGitInfo`).

- **Reading.** Through the folder's `GitService`, on a lease held while the pane shows. It uses the calls that answer
  each caller (`status`, then `log`, `branches`, `remotes`, `stashList`, `worktrees` and `tags` on the root that status
  found), never the IDE window's "latest call wins" ones, so it supersedes nothing of an IDE window on the folder. The
  six reads after the status are drawn together once the last comes back: the pane never mixes two readings. A result
  for a folder the pane has left is dropped (a generation counter).
- **When it reads.** On showing a folder; on `filesChanged` (an agent write no event tells of, a squash or merge from
  the header); on the transcript's `Busy(false)`, `TurnFiles`, and the end (completed or failed) of a tool call of kind
  edit, delete, move or execute (the agent commits and switches branches from its shell); when the window comes back to
  the front (Git run elsewhere); and on Refresh (`ade.git.refresh`, the ↻ button). Every trigger but Refresh waits
  400 ms (`SETTLE`), so a burst of tool calls makes one reading, and a reading asked for while one runs follows it
  rather than superseding it (no starvation). Its stripe spinner shows only until the first reading of a folder is
  drawn.
- **Summary.** The branch, or the commit a detached HEAD is at; the upstream line (up to date, *N commits to push*,
  *to pull*, diverged, gone, or none: not pushed); an operation in progress (`GitOperation`, amber like the IDE's
  operation banner); the uncommitted files counted by kind ("Conflicts: 1 · Staged: 2 · …", label-and-number so the
  catalogs need no plural forms); and the repository's top folder when the chat's folder is below it.
- **Sections.** A `TreeView`, root hidden: Uncommitted (≤ 200, conflicts first), Recent Commits (20), Branches (≤ 50,
  the current one first), Remotes, Stashes, Work Trees (only when there are two or more) and Tags (newest 10). A cut
  section says so in its title ("Branches (50 of 55)"); an empty one is left out. A section the user folds stays folded
  across readings and folders while the window lives. Each row has a glyph (a status letter, ● for the current branch
  or work tree) and a spoken text in words (ACC-05).
- **Opening.** Enter or a double-click: a file opens in the IDE window on the folder; a remote opens its web page
  (`GitWebLinks.repo`); anything else shows that window's Git Log (`AdePaneHost.GIT_LOG`), as Show in IDE does.
- **Not here.** No staging, committing, pushing or branch switching: the session header and the PR pane do those for
  the session's own work, and the IDE's Commit and Git Log windows for the rest.

### Row menus, Copy and commands

Each list and the tree has a right-click menu (MENU-05), opened by Shift+F10 or the Menu key too. Its rows are
commands that `AdePanes.register` adds to the window's registry. Each acts on the pane that shows:

| Command | What it does |
| --- | --- |
| `ade.pane.openInIde` | The pane's Open in IDE |
| `ade.pane.openSelected` | Opens the selected row in the IDE: a file, a problem at its line, a test's source |
| `ade.pane.copySelected` | Copies the selected row: a file's path, a problem in words, a test with its failure. The keymap's Copy chord does the same. |
| `ade.files.refresh` | Reads the Files pane's expanded folders and its viewer again |
| `ade.files.quote` | Puts the Files viewer's selection (or its caret's line) in the composer, fenced, with its path and lines (`Ctrl+L` in the viewer) |
| `ade.git.refresh` | Reads the Git pane's repository again |
| `terminal.focusEditor` | From a terminal, the focus goes to the transcript (registered by `AdeSessions`) |

## Performance

The PR parts load only with the ADE window (`AdeClassesNotLoadedTest`). Their one timer is the watch's poll: a
`PauseTransition` of 15 s or more, only while the window has the focus and its shown chat has an open pull request.
No IDE hot path is touched (the IDE gains one method, `GitHubCoordinator.reviewPrIn`).

The rule: **a pane that is not visible does no work per event.**

- **Hidden panes are detached.** A hidden pane is detached from every `TranscriptModel`. The model's broadcast loop
  never reaches it, so the cost of a transcript event is the same with the column hidden, another pane shown, or no
  pane built. Panes that arrive later never attach.
- **How it was checked.** `AdePanesFxTest.aPaneNotOnScreenListensToNoModel` asserts `TranscriptModel.viewCount()`:
  - 0 while the column is hidden;
  - 1 (the pane on screen) when Plan or Tasks shows;
  - 0 again when the column hides or a later pane shows.

  It also asserts that a plan sent while the Plan pane was hidden did not change it. It is caught up from the model
  when the pane shows again. `switchingChatsSwitchesTheModelWithNoStaleUpdates` asserts the same for the old chat's
  model after a switch and after `dispose()` (PERF-13).
- **A shown pane does little per event.**
  - The Plan pane returns at once for every event but `Plan`, `UserPrompt`, `Permission`, `PermissionSettled`,
    `Busy` and `Cleared`, so reply and thought chunks cost it nothing. The last four set a field, and show or hide the
    waiting plan.
  - The Tasks pane acts on `Plan`, `Busy` and `Cleared`. A `Plan` replaces one list item. `Busy` refreshes only the
    visible cells.
  - `aLateAttachRedrawsEachListOnceNotPerReplayedEvent` attaches to a chat of 500 turns. It asserts that each list
    changed exactly once during the replay, and that later chunks changed nothing.
- **The model's own cost.** A `Plan` event now also updates the last `PlanRun`. That is one deque operation and an
  `Instant` read, only for plan events, which come a few times per turn.
- **Panes build on first show** (PERF-14/15). The window builds no pane for a hidden column. It builds only the pane
  that shows.

### The folder panes

- **The Run pane's scan** is the one timer of the folder panes: at most one scan per 3 s, only while the pane shows in
  a window on screen, off the FX thread. On Linux a scan with no listening socket of the user reads two small files;
  otherwise one `stat` and one `readlink` per process, and `fd` tables only of the user's processes in the folder. A
  hidden pane schedules nothing (`AdeRunningSectionFxTest.oneScanRunsAtATimeOnlyWhileShownAndOnScreenAndHidingStopsIt`).
- **Hidden, they hold nothing.** `leave()` detaches from the transcript, removes the diagnostics and test-run
  watchers, and closes the lease. A transcript event, a diagnostic report or a test result reaches no hidden pane, and
  queues nothing for it.
- **How it was checked.** `AdeFolderPanesFxTest` asserts, after a pane is hidden or moves to another chat:
  - `TranscriptModel.viewCount()` is 0;
  - `ProjectServices.testWatcherCount()` and `ProjectDiagnostics.watcherCount()` are 0;
  - `ProjectServicesRegistry.leaseCount(folder)` is 0.

  `theProblemsPaneListsTheTouchedFilesDiagnosticsLiveAndOpensTheLine` sends a report while the pane is hidden and
  asserts that nothing was queued for it (`refreshQueued()`). It also asserts that the pane catches up when shown.
  `switchingChatsMovesEveryPaneAndLeavesNothingBehind` checks every folder pane after a switch and after
  `dispose()`.
- **A shown pane does little per event.**
  - Changes from other threads are drawn once per pulse (`refreshSoon`).
  - The touched-files reader rebuilds its set once per attach, from the replay, and hears nothing per replayed event.
    After that it acts only on tool calls and turn summaries.
  - The Files pane reads the disk off the FX thread. It keeps no file watcher, so a hidden pane leaves none.
- **Terminals.** A hidden Terminal pane's terminal is out of the scene, so it draws nothing. Its shell runs on, as a
  hidden IDE terminal's does. Shells end when no live chat works in their folder, and when the window closes.
- **The cost to the rest of the app.** M2's services gained a watcher list each. With no watcher, a report or a test
  result costs one empty loop. No hot path of the IDE is touched.

## Tests

| Test | What it covers |
| --- | --- |
| `AdePlanActionsFxTest` | Open plan shows the Plan pane with the waiting plan's text, gone once answered; a comment about the selected task reaches `FakeAcpAgent` as a prompt |
| `AdePanesFxTest` | Copy rows and commands, as Markdown; Plan updates live; glyphs, priority, spoken rows; late attach; switching chats with no stale updates; hidden panes detached; Tasks order, states, bound and clear; one redraw per replay; stripe names and `:open`; placeholders |
| `AdeSidePanesFxTest` | The `tool.ade*` commands show, hide and focus panes, and `ade-state.json` keeps the choice; a hidden column stays hidden on reopen; Window ▸ Side Panes; the region cycle reaches and skips the pane; the pane follows the chat the sidebar shows |
| `TranscriptModelTest` | One `PlanRun` per turn, `arrived` kept and `updated` moved, empty plans ignored, the bound, `clear()` |
| `AcpJsonTest` | A plan entry's `priority` is parsed, and is empty (never null) when absent |
| `AdeDiffPaneFxTest` | Agent changes per file and hunk, with turns; Alt+↓/↑ wrap and Enter opens the line; K keeps one hunk and leaves the other; U undoes one hunk in the file and the echo's Undo puts it back; a hunk the file no longer has is not undone; a worktree's branch first, K folds a hunk; a hidden pane listens to nothing and reads nothing, a shown one reads as turns end |
| `AdeDiffPaneFxTest` (item 3, 7) | The scope switch offers Branch, Uncommitted, Since review and Last turn with its turn box, and each reads its own changes; R marks a file reviewed in the record, folds its hunks, and a change makes it unreviewed and drops the mark; a mark in the record shows when the chat is shown again; S sends every open comment as one prompt grouped by file and line, marks them sent not resolved; a reply makes a comment wait again; a send the window refuses marks nothing; the Branch scope asks to leave out what its base has (S12); the toolbar is drawn whole at the default pane width (S4), and at the 280 px minimum the switch is one menu button (N3); every control, row mark included, has an accessible name (P3) |
| `AdeReviewedTest` | Fingerprints ignore line ends; keys relative to the chat's folder; a mark holds while the text is the one marked |
| `AdeReviewCommentsTest` | Only open comments on the folder's files wait, until sent as they are; several comments make one prompt grouped by file and ordered by line |
| `AdeWorktreeSessionsFxTest` | In the real window: the Diff pane sends review comments through the composer, the transcript shows them, and reviewed files are kept in the catalog |
| `SessionCatalogTest` | `reviewedFiles` and `worktreeSnapshot` are optional, odd values are skipped, and an update writes them |
| `AdeDiffPaneFxTest` (round 2) | A Branch hunk at a file end with no final newline gets a note, not nothing (D3) |
| `AdeHunksTest` | Hunks from two texts and from Git's patch, with context; Keep and Undo of one hunk; a new file; a file changed since; CRLF |
| `AdeRunningSectionFxTest` | The Run pane's Running section: the IDE's runs and the scan merged by process id, with where each came from and its spoken text; Open and Log (an IDE run's window, the agent's log file under its row, Open in IDE from there); Stop asks first for a process Editora did not start, naming the agent for one the chat's agent started, and never for an IDE run; the commands act on the row the keyboard is in, and the row menu is tagged; one scan at a time, none while the window is hidden, none after the pane hides (a scan under way is dropped); a chat switched mid-scan is scanned after; fifty apps scroll within their share of the pane, the tests stay in the window and the keyboard scrolls a row in; a real server a child JVM runs in the folder is found as the agent's |
| `AdeRunLogFxTest` | An app's output (T9): Log shows it under the app's row with the keyboard in it, not in the IDE; Errors, Warnings and All; lines written later followed, a line without its line break shown then read whole; the app ended, its output stays; hidden, nothing followed, and shown again it is back; a Java and a Python frame open in the Files pane at the line, one outside the folder in the IDE, one not found said; Ask the Agent drafts the trace with the 20 lines before it, and the pane's Ask the Agent does too from the output; none without an exception; a rotated and a truncated file start again from their first line |
| `AdeRunLogLinesTest` | Levels and continuation lines, a Java trace and a Python traceback (chained) as numbered error blocks with their frames linked, words in a message that are no trace, the unfinished last line read without moving on, the excerpt Ask the Agent takes, a frame's file found under the folder |
| `AdeRunningAppsTest`, `AdeAppLabelsTest` | The merge (IDE runs listed, deduplication by process id, agent by ancestry or command, helpers, agent programs and other Editoras' helpers left out), what runs in another worktree below the folder left out, the log kept only when its file is there; names from command lines; shell lines split into pipelines and redirections; a process matched to the command that started it |
| `ListeningParsersTest`, `ListeningScanTest` | `/proc/net/tcp`, `lsof` and `netstat` fixtures; the `/proc` reader on a fake `/proc` (another user's processes and sockets, a folder elsewhere, no listening socket); `lsof` and `netstat` asked only what they need; this OS's scan finds a child JVM's server and `stopHandleTree` ends it |
| `AdeFolderPanesFxTest` | Each folder pane's content, following the chat shown, opening in the IDE, and leaving nothing behind: one terminal per folder, kept while its chat lives and ended after; the terminal takes the focus and lets the region cycle out; the Files tree, marks, file-type glyphs, viewer and its syntax colours (and their cap), Enter at the caret line, a new file listed without a watcher and without moving the selected row; Enter and double-click on folders and files; Run / Test live from a played `go test -json` run; Problems live, filtered to the touched files, Enter at the line; the touched files read from tool calls and turn summaries; the commands act on the pane that shows; a pane shown and focused in one event (before a pulse makes its skins) still takes the focus |
| `AdePrTest` | The draft from the chat; the Fix checks prompt and its fence; the number read from a created address; the poll schedule and when it stops; failing checks; each problem's words; the branch read with git (ahead, behind, upstream, unpushed, the remote's default base, detached, an unsafe name never passed) |
| `AdePrFxTest` | The pane with no pull request (branch, pushed or not, Open PR) and with one (title, state, checks, comments; Enter opens the comment's line; Open in IDE); a hidden pane does not listen; the poll runs only while the chat is shown and the window focused, and a due poll waits for the focus; no forge asked for a chat with nothing to ask; a merge said once; an agent-opened pull request adopted, an old merged or closed one of a reused branch name not (W2); the banner and its Fix checks; Open PR asks first, pushes, creates and writes the record; Cancel does nothing; each failure path (no remote, no forge, forge off, no client, no sign-in, nothing to offer, no branch, push failed, create failed, already has one); the app's host on a real repository with no client run; the rendered rows (each check's shape, resolved and outdated comments), the selection kept over a redraw, Copy on a check, and the note for each obstacle (no folder, no remote, a git error, a failed lookup); the real Open PR dialog (the draft, the push line, no title means no button) |
| `AdePrServicesFxTest` | The app's host against a `gh` stand-in script: ready, signed out, no client; the branch's pull request with its checks and threads; another number read by number; no pull request; a failed lookup; the failing run's log; create |
| `AdePrSessionsFxTest` | In the real window: the banner over the transcript; Fix checks drafts the prompt with the log in the composer and sends nothing; Open PR from the command writes the number and forge on the catalog record; a merged pull request archives its chat and leaves its worktree, never asking to remove it; a chat brought back is not archived again; a merge seen during a turn archives the chat when the turn ends |
| `AdeSidePanesFxTest` | In the real window: the Files pane follows the chat's folder, the region cycle reaches it, and Enter opens the file in the IDE window on the folder; the app's pane host starts a real shell in the chat's folder and opens each Open in IDE target (Terminal, Test Results, Problems, Project) in the IDE window on it; a program running in the Terminal pane is asked about before the window closes, Quit, or its chat's archive or delete ends it |

Line coverage of the new ui classes from these tests: `AdePanes` 98 %, `AdePlanPane` 98 %, `AdeTasksPane` 98 %, above
the 89 % that the `ui` floor needs ([ade-sessions.md](ade-sessions.md)).

## The PR pane

Item 4 (Open PR) and item 15 (the PR and checks banner) of the [UX comparison](ade-ux-comparison-2026-12.md), and
M6's PR pane in [ade-plan.md](ade-plan.md). Everything goes through the IDE's Forge layer
(`com.editora.github`: `GitHubService`, `ForgeCli`, `ForgeReview`), so GitHub (`gh`) and GitLab (`glab`) are one
implementation and there is no second client.

### Where the data comes from

`AdeSessions` keeps one `AdePrWatch` per window. It follows **only the chat the window shows**, whether or not the PR
pane is on screen, because the banner needs it too:

- **The branch**, read with git in the chat's folder (`AdePrServices.readBranch`): the branch checked out (the
  chat's own when it has a worktree), its base (the record's `baseBranch`, else the remote's default), commits ahead
  and behind the base, its upstream, and how many commits the upstream lacks.
- **The forge**: the repository's remote URLs against each forge that is on in Settings, matched as the IDE matches
  them (`GitHubRemote.anyOn` with the client's signed-in hosts). The client's availability comes from the same
  `GitHubService.detect` probe as the IDE's. What is missing is a `Problem`: no repository, no remote, no forge (or
  its support is off in Settings, which is then named), no client, no sign-in.
- **The pull request**: `GitHubService.branchChecks` in the chat's folder (the branch's pull request and its checks).
  When the record names another number (a merged GitLab merge request, which `branchChecks` does not list), it is read
  by number with `prView`. On a full read the review threads come from `ForgeReview.read`; a poll does not read
  them again.

A chat with no pull request number and no worktree branch never asks the forge: its pane shows the branch only. A chat
with a worktree branch whose pull request the agent opened itself (it ran `gh pr create`) has it **adopted**: the
number and forge go on its record. Only an open or draft pull request is adopted: `gh pr view` answers a branch's
pull request in any state, so a merged or closed one is an older chat's of a reused branch name, and adopting it would
archive the new chat (full review W2). Naming a worktree counts a remote `agent/<name>` as taken too, so a new chat
gets a fresh name.

### What the pane shows

- **No session**, **no folder**, or **reading** as a one-line note.
- **No pull request:** the branch against its base ("agent/fix → main: ahead 3, behind 1") and whether it is pushed
  (not yet; pushed, every commit; or how many commits the upstream lacks), and **Open PR…**. A problem (no remote,
  not signed in…) is said in words.
- **A pull request:** "Pull request #12" in the head, its title, its state and checks ("Open · 2 passed, 1 failed, 0
  pending, 0 skipped"), the checks list (✓ ✗ ○ –, each with its word for a screen reader) and the review comments,
  unresolved first. **Enter** (or a double-click) on a comment opens its file at its line in the IDE window on the
  chat's folder; the path is the repository's, resolved against its top. **Open in IDE** opens the pull request in
  the IDE's review view (`GitHubCoordinator.reviewPrIn`, the same tab as the GitHub tool window's). `ade.pane.openInIde`,
  `ade.pane.openSelected` and `ade.pane.copySelected` act on the PR pane too.
- **What the pull request's page says** (`PrFacts`, under the state line), each line hidden when the forge said
  nothing of it:
  - who opened it and when, and when it last changed ("Opened by ada 2 hours ago · updated 5 minutes ago");
  - its size: lines added and removed (GitHub; GitLab's answer has no counts) and files changed;
  - **whether it can merge**, only while it is open, with a glyph of its own shape and a colour (ICON-18, ACC-05):
    ✗ conflicts with the base (red), ! behind the base or blocked by a missing required review or check (amber),
    ✓ a failed check that is not required (amber), ✓ ready to merge (green), ✓ no conflicts (green, when only
    `mergeable` is known), ○ a draft or not worked out yet (muted), and "Auto-merge is on." after it. GitHub's `mergeStateStatus` and `mergeable`; GitLab's
    `detailed_merge_status` (else `merge_status`) and `has_conflicts`, mapped to GitHub's states;
  - its reviews: the review decision (GitHub), each reviewer's latest verdict ("Approved by …", "Changes requested
    by …", "Commented: …") and who is still asked ("Waiting on …", users and teams). GitLab's answer has no
    approvals, so it names the reviewers ("Reviewers: …") and says nothing when there are none; GitHub says "No
    reviews yet.";
  - its labels, assignees and milestone, on one line;
  - **its description**, rendered as Markdown as the IDE's review view renders it (`PrReviewPane.renderMarkdown`),
    folded to 6 lines or 500 characters with Show more / Show less. A poll that reads the same description leaves
    it as the user left it.

  They come with the reads the pane already makes. The ADE's `gh pr view` asks for `GhCli.PR_FACT_FIELDS` too
  (`branchChecks(…, facts)`, `prView(…, facts)`); the IDE's status-bar poll and review view do not, because GitHub
  works the merge state out on request and it made each read about 200 ms slower (584 → 817 ms, six runs). GitLab's
  merge request answer has them anyway. Auto-fix's GraphQL query (`GhPrWatch.QUERY`, at most 20 of each list) asks
  for them and the description, so the pane shows the same while Auto-fix feeds it, **except `mergeStateStatus`**
  (about 110 ms of every poll, for every watched pull request): a fed pane knows only `mergeable`, and says "No
  conflicts with main." rather than "ready to merge". The rest added about 30 ms to the poll (738 → 769 ms). A change in the merge state or the
  review decision is a change for the poll (`AdePr.Status.fingerprint`): GitHub works mergeability out lazily, so a
  first "not worked out yet" is read again soon.
- **The base the branch is counted against** is the pull request's once the forge named it, else the record's
  `baseBranch`: a session started from one branch whose pull request goes into another (the agent opened it with
  `gh pr create`, or the base was changed on the forge) counts ahead and behind, and lists its commits, against where
  they will merge. The watch reads the branch again when an answer names another base than it was read against.
- **The branch's commits** (T10 of [ade-ide-tools.md](ade-ide-tools.md)), with or without a pull request: the commits
  ahead of the base, newest first, at most `AdePrCommits.MAX` (200; a line under the list says when the branch has
  more). Each row shows the subject, then the short hash, the time ("2 hours ago", the Git Log's words) and where it
  came from: **Turn N**, a link, when a turn of the shown session made it, else "Not from this session". The link (and
  `ade.pr.showCommitTurn`, *Side Pane: Show the Commit's Turn*, also in the row menu) scrolls the transcript to that
  turn's prompt, leaving review mode first; a turn dropped from a long transcript's start is said in the echo area.
  **Enter** (or a double-click, or `ade.pane.openSelected`) opens the commit in [review mode](#review-mode-p8), read-only.
  Copy copies the full hash. A branch with nothing ahead of its base lists nothing.
- **Right-click** (MENU-05): a comment has Open and Copy; a check has Copy (its name); a commit has Open, Show the
  Commit's Turn and Copy. The keymap's Copy chord copies the selected row of any list.
- **Colours:** a failed check is red and a passed one green. Pending, cancelled and skipped checks take the muted
  ink, because none of them is broken or a warning (ICON-18).
- **Refresh** reads everything again (`ade.pr.refresh`).

### Which turn made a commit

`AdePrCommits.turns` walks the shown session's transcript once per read, keeping the number of the last prompt seen.
A commit is the session's when the transcript shows it being made:

- a tool call (the agent's, or a subagent's, which counts as the turn that ran the subagent) whose command runs `git`
  and whose output holds git's commit line, `[agent/fix 1a2b3c4] Fix the parser` (also the `(root-commit)` and
  `detached HEAD` shapes; `git revert` and `git cherry-pick` print it too). A `git log` that only lists a commit does
  not count;
- the line the ADE's own **Commit…** writes in the transcript once it committed (`ade.commit.line`, "Committed 1a2b3c4
  on agent/fix: …"), matched by the hash in it. A commit made this way before the first prompt is "From this session"
  with no turn to go to.

Git prints a short hash; a commit matches when its full hash starts with it. The first turn that printed it wins.
Anything else, a commit made in a terminal, in the IDE or by another session, is "Not from this session".

### Reading the commits

One `git log --pretty=format:%H%x1f%h%x1f%ct%x1f%s -n 201 <baseRef>..<branch>` (`AdePrServices.readCommits`, off the
FX thread), where `baseRef` is the base as the branch read compared it (`main`, else `origin/main`). The branch read
also takes the branch's head (`AdePr.Branch.head`, one `git rev-parse`). The pane reads the commits:

- when it shows (it follows a chat), once;
- when the watch reads the branch again (a turn ended, Refresh, the ADE's Commit… or a way back moved it) **and** the
  head, base or count moved. The same head is not read again.

A hidden pane reads nothing: it does not listen to the watch. Matching turns walks the transcript on the FX thread
only after a read, so it costs nothing between commits.

### Open PR

`ade.openPr` (Session menu, and the pane's button) runs `AdeOpenPr`:

1. A chat that already has a pull request is told its number; nothing runs.
2. The forge is found. With no remote, no forge, its support off, no client or no sign-in, the echo area says what
   is missing (the sign-in command is named), and nothing else runs.
3. The branch is read. A detached HEAD, no remote, no known base, or no commit ahead of the base is refused in words.
4. **It asks.** A dialog shows the title (the chat's title, else the branch humanised) and the description (the
   chat's last recap), both editable, where the pull request goes ("From agent/fix into main on GitHub"), and, when
   the branch is not pushed with every commit, that it is pushed first. Its button says so: Push and Open PR. Cancel
   pushes and creates nothing.
5. The branch is pushed through the folder's own `GitService.runNetwork` with `GitService.pushArgs` (its upstream set
   when it has none), as the IDE's Push does, credential prompts included.
6. The pull request is created with `GitHubService.prCreate` against the base, never as a draft.
7. Its number, read from the address the client printed, and the forge go on the catalog record through
   `SessionCatalogs.run(Consumer)` (`SessionRecord.withPullRequest`), the ordered catalog chain.

A failed push creates nothing; a failed create writes nothing. Either says the client's first line of error.

### The banner

`AdePrBanner` sits at the top of the middle column (over the transcript, under the session header) while the shown
chat has a pull request, and is hidden otherwise. It says the number, the state and the checks, with a glyph of its
own shape per state (✓ passed, ✗ failed, ○ pending, ⇄ merged, ⊘ closed) and a style class per state.

- **Fix checks** shows only while the pull request is open and a check failed or was cancelled
  (`ade.pr.fixChecks`). It fetches the end of the failing checks' logs the forge gives (`ForgeCli.logIdOfCheck`,
  then `runFailedLog`, at most two logs, 60 lines each) and drafts a prompt: the failing checks by name, an instruction
  not to disable or skip tests or loosen assertions, and the log in a fence. The prompt goes in the composer, after
  anything already written there, and the focus goes to the composer. **It is never sent**: the user reads, edits and
  sends it. A reply that arrives after another chat was shown is dropped.
- **Details** shows the PR pane.

### Polling

While the shown chat has an **open** pull request, the watch asks the forge again on the IDE's status-bar checks
schedule (`ChecksPoll.delaySeconds`): 15 s, 30 s, 1 min, 2 min, then every 5 min, starting over when the state, the
head or a check changed, and stopping after `ChecksPoll.MAX_ATTEMPTS` answers with nothing new. A merged or closed
pull request is not asked again.

- **Only the shown chat.** Showing another chat, a closed one or the empty state drops the poll; nothing is asked for
  a chat not on screen.
- **Only while the window has the focus**, as the IDE's checks poll: a poll that comes due without it waits, and runs
  when the focus comes back. A minimized or hidden window has no focus.
- **The pane.** A hidden PR pane does not listen to the watch; the watch's polling serves the banner, which shows
  whenever the chat does.
- A turn's end reads everything again (the agent may have committed or pushed).

### Archived when merged

When the watch sees the shown chat's pull request merged, `AdeSessionPr.archiveOnMerge` archives the chat with Undo in
the echo area, as Archive does, but **leaves its worktree alone**: removing it is not offered and stays its own
action. A chat whose turn still runs is archived when the turn ends. A chat brought back after it was archived this
way is not archived again for the rest of the window's life.

## Not done here

- The PR pane: merge, review submission and replies to comments are the IDE's (Open in IDE). Auto-fix is planned in
  [ade-autofix.md](ade-autofix.md). A merge is seen
  only while the chat is shown. An Undo of the archive-on-merge is kept for the window's life only, not in the record.
- With an IDE window open on the folder, the Run pane's test run and Problems show only the windowless runs and diagnostics, and say
  where the rest is. Showing the window's own results here is a follow-up.
- The Run pane shows the windowless test runs only. The IDE's runs of a program show in its Running section, the
  Run console's only (a configuration run in a Terminal tab is not listed, unless it listens on a port from the folder).
- On Windows the Running section places a process by its command line, so one started with a relative path is missed.
- The Files viewer has no syntax colouring.
- The Run pane's Start starts shell, Make, npm, Node.js and Python configurations only; the others need an IDE window
  (G13). A configuration's run is not kept past the window: a new window does not list what an earlier one started.
- Kept branch hunks, and which comments were sent, are not stored: a new window counts every open comment again.
  (Review mode adds comments on lines since P8; the Diff pane itself still does not.)
- Review mode: no side-by-side view, and no AI-drafted commit message (the draft is the session's title and the
  agent's last answer). The "AI review pass" of round 2, idea 9, is not built.
- Default chords for `tool.ade*`, with the other ADE-only commands (see The stripe and the menu).
- Clicking a task to jump to where the agent worked on it. ACP plan entries carry no location.
