# ADE sessions: sidebar, transcript, composer

The second half of milestone M3 in [ade-plan.md](ade-plan.md). The launch half ([ade-launch.md](ade-launch.md))
made an empty ADE window. This half fills it with agent chats. A chat can be created, run, resumed, renamed, pinned,
archived and deleted with only the ADE open. A chat that an IDE window runs is shown live in the ADE from that
window's own session.

**One word (decision 2, UI/UX review 2026-12-11, W2).** What the user reads in the ADE says *session*: the IDE's AI
Agent panel says *chat* for the same thing, and the guide says once that a session is the ADE's name for an agent
chat. The code and these notes keep *chat* where it names the catalog record or the IDE's list. `AdeCatalogToneTest`
fails when an ADE-only key (`ade.*`, `command.ade.*`, `command.tool.ade*`) says chat in any of the 11 catalogs; a key
the IDE shows too is worded for both windows.

The design is in [ade-ui-design.md](ade-ui-design.md). The pieces are in `com.editora.ui`, because `AgentSession`
and `AgentCoordinator` are package-private there.

| Class | What it is |
| --- | --- |
| `AdeSessions` | The window's content (`AdeWindow.Content`): what each side shows, the commands; wires the rest |
| `AdeChatLifecycle` | The life of the chats: open, resume, start, send, stop, move, archive, delete, let go; the window's one `disposed` guard |
| `AdeSessionRecords` | The catalog as the window hears it: the records as last listed, every write, a failed open retried, a chat made here kept until listed |
| `AdeChat` | One chat the window holds: run here (`AdeChatPlace`) or by an IDE window; its record helpers |
| `AdeSessionList` | The sidebar: the IDE's projects with their chats, Needs you, Other folders, a filter, the archived view |
| `AdeProjects` | Which IDE project a chat belongs to: the longest project root holding its folder, real paths compared |
| `AdeReadyToMerge` | Which done chats are ready to merge: git asked off the FX thread, once per chat state |
| `AdeComposer` | The prompt box under the transcript, one card (P4): mention chips, the field, a bar with +, the agent, effort, model and mode chips, the context ring and one round Send / Stop / Queue button; the queue's rows over it |
| `AgentPromptAssist` | What both composers (`AgentPanel`'s and `AdeComposer`) share: the `@` and `/` list, mention chips, attachments (picker, paste, drop), prompt history |
| `AdeMentions` | The ADE composer's `@` source: a chat folder's Git changes, files and symbols, walked off the FX thread |
| `AdeNewSessionDialog` | New session: folder, agent, first prompt |
| `AdeSessionHeader` | The line over the transcript: project, base → branch, +N −M, Review, Commit, the ways back |
| `AdeChatPlace` | `AgentSession.Place` for a chat with no IDE window |
| `AdeChatOwner` | What each chat asks of the window (`AdeChatPlace.Owner`); its `Events` go back to `AdeSessions` |
| `AdeSplitView` | The middle column: one side, or two side by side, with the focused side marked |
| `AdeEmptyStates` | The middle column with no transcript: a chat not open here, no chat, the keymap question |
| `AdeChatSide` | One side of the middle column and the chat it shows: the focused one, or the parked one beside it |
| `AdeSides` | The middle column's two sides: which is focused, the swap, which side shows a chat, the saved split |
| `AdeIdleAgents` | Which chats let go of their agent: the idle delay and the cap on live external agents (pure, own clock) |
| `AdeIdleRelease` | The idle release itself: the timer, the chats it released, and releasing them per `AdeIdleAgents` |
| `AdeAttention` | Getting you to the chat that needs you: next waiting, auto-advance, Ctrl+1…9, notifications |
| `AdeLooksStuck` | Looks stuck (H7): a `LoopWatch` per running chat, its row's state and its dock's Nudge, Let it run, Stop |
| `AdeChatActions` | What a chat's transcript asks: Rewind to here, the recap's buttons, the plan actions |
| `AdeSessionPr` | The shown chat's pull request: the watch, banner, Open PR, Fix checks, archive on merge |
| `AdeHeaderActions` | The session header's commands: Review, Open in IDE, Commit, the ways back, Hand off, and why not |
| `AdeStatePill`, `AdeUsageRing` | The session header's state pill (with the working clock) and the plan's usage ring (P9) |
| `AdeHistoryRecorder` | Local History for an agent's writes to closed files, with no IDE window |

`AdeController` (in `com.editora.ade`) only knows the `Content` interface, which has the sidebar, the centre
column, a title, the commands, the Session menu rows, `mayClose()` and `dispose()`. `AdeWindows.Host.content()`
builds the `AdeSessions`. That keeps every `com.editora.ade` reference in `AdeWindows`, as
[ade-launch.md](ade-launch.md) requires (`AdeClassesNotLoadedTest`).

## The catalog is the list

The sidebar shows `SessionCatalog` (`sessions/index.json`, milestone M1c). `SessionCatalogs.open()` opens
it once, off the FX thread, and caches it. `AdeSessions` observes it (`AdeSessionRecords`), so a change from any
window shows in every ADE window.

Every catalog write, the IDE's and the ADE's, is a task on one ordered chain:
`SessionCatalogs.of(shared).run(Consumer<SessionCatalog>)`.
- The tasks run one at a time, in the order they were given, off the FX thread. The FX thread never waits for the
  disk.
- `SessionCatalog.list()` reads a snapshot kept as the records change, without the lock a write holds through its
  fsync, so the ADE's first listing on the FX thread does not wait for a write under way (ADE review 2026-12 round 2,
  L5). `find` still takes the lock.
- A status change cannot land before the add it refers to.
- A task that fails is logged, and the next one runs.
- `SharedConfig.shutdown()` waits up to two seconds for the tasks still queued, so a status set as the chats close
  reaches the disk.

The IDE adds its chats to the catalog too. `AgentOpsHost.rememberSession` runs one task on the chain that finds the
catalog record with that ACP session id and touches it, or adds one. Two quick remembers of the same chat (a
resume, then its first prompt) therefore leave one record. A chat remembered in another folder than its record's
(Agent: Hand Off to Worktree…) gets that folder as its worktree folder, so the worktree's window finds it. A chat in
a private folder is stored with an empty folder and shows under **No project**.

**Schema 3** (G11, Mark done): a record's `markedDone`, written only when true. A schema-2 index reads with every
chat not done. An older build that meets a schema-3 index copies it to `index.json.v3.bak` first and drops the field
when it writes; coming back, `SessionCatalog.load` reads the copies newest first (`.v3.bak` for done marks, `.v2.bak`
for side-session links, as [ade-side-sessions.md](ade-side-sessions.md) "Downgrades" says) and gives a chat its done
mark back only when the chat has no activity since the copy (`updatedAt` not newer): a turn the older build ran would
have cleared it. A copy that gave something back is renamed `.restored`, any other `.stale`, at the first write.

## The IDE's Chats list is the same catalog

Decision 7 (2026-12-08): the AI Agent panel's Chats list shows the catalog the sidebar shows.

- `SessionCatalogs.chats(Consumer)` hands the FX thread one list for every IDE window. It is the catalog's
  chats that are not archived and have an ACP session to resume (`CatalogChats.entriesOf`, pure), most recently
  updated first.
- The list is taken by a task on the chain, which also puts an observer on the catalog. A change made through the
  chain therefore lands either before that first list or after the observer is in place, and its rows reach the FX
  thread after the first list (`Platform.runLater`). A change that leaves every row as it was (a status, an unread
  mark, a pin) changes nothing in the list, so the windows do not list their worktrees again for it.
- A row is still an `AgentSessionHistory.Entry`, so the Chats list, the resume picker and `--resume` are unchanged:
  `CatalogChats.entryOf` maps the ACP session id, the folder (the worktree's, else the project's, `""` for a
  private one), the title, the agent, and `updatedAt` from milliseconds to seconds.
- A chat with no folder (`""`) is never taken for the current directory: `AgentCoordinator.folderOf` returns null
  for it, and `AgentSession.resume` starts it in a new private folder.
- Rename… and Delete… in the Chats list write the catalog (`AgentOpsHost.renameInCatalog`, `forgetInCatalog`; Delete
  deletes the record, as the ADE's Delete does). A chat the ADE adds, renames, archives or deletes shows in every IDE
  window's list at once, and the other way round.
- `agent-sessions.json` stays as a write-only mirror: the IDE still writes it on remember, rename and delete, but
  reads it only for that. A build without the catalog (a downgrade) keeps its resume history. The catalog imported
  it once, and it no longer feeds any list.
- The catalog opens when the Chats list is first needed: the agent panel's first build, the resume picker,
  `--resume`, or the first chat remembered. That is where `agent-sessions.json` was first read before. Nothing on an
  IDE-only start with the panel closed opens it.

## The sidebar

- The IDE's projects are the tree ([ade-projects.md](ade-projects.md), all four of its decisions taken). Top to
  bottom (`AdeSessionList.tree`):
  - **Needs you (n)**: every chat waiting on you, or failed and still unread (once shown, a failed chat lists under its
    project with its red × dot), from every project, each row naming its project. It never
    folds, so a folded project never hides a waiting chat. A chat whose folder's trust question is open counts as
    waiting, and its row shows the amber ! dot (`AdeSessionList.setAsking`, M6 check S9): the question is a modal
    dialog, so the mark is the list's, never written to the catalog.
  - **The projects in use**: those with chats here or an IDE window open on them, the newest activity first (an open
    one first at equal activity). A heading is a chevron, the IDE's name for the project, its count (Needs you's
    chats too) and a **+** shown on hover or focus that starts a session there.
  - **All projects (N)**: the IDE's other projects, by name; folded until opened (decision 1). While no project has a
    session (no project in use, as on a first launch) it is open, so the empty state's "start a new one" has somewhere
    to point; a fold by the user then holds for the window (`allProjectsShut`, not kept). UI/UX review 2026-12-11, V5.
  - **Other folders**: a heading per folder that is no IDE project, with **Add as project** (decision 2: the ADE
    never adds one unasked). A project removed in the IDE leaves its chats here, nothing archived (decision 4).
  - **No project**: the chats with no folder.
- `AdeProjects.Matcher` maps a chat to the project whose root holds its folder (its worktree's when it has one), the
  longest root winning, compared as real paths, case-folded on Windows and macOS; a remote root takes nothing. It is
  built once per project-list change and resolves each folder once; the chats are placed once per catalog or
  project-list change (`AdeSessionList.placings`), never per row or frame. `ProjectManager.addListener` tells the
  sidebar (and every IDE window's project menus) of an add, a remove or a rename.
- A heading folds by its chevron, a double-click, Left and Right (Left on a chat goes to its heading), Enter, its menu
  or **Session: Collapse or Expand Project**; the folds and All projects' state are kept in `ade-state.json`
  (`collapsedGroups`, `allProjectsOpen`). Up and Down stop at chats, and at a heading that is folded or has no chat,
  the only way to it. A heading's accessible text says its name, count and whether it is folded. Its menu: **New
  Session Here**, **Open in IDE**, **Add as Project** (an Other folders heading), **Collapse** or **Expand**, each a
  command row.
- The By status grouping and its sort button went (decision 3 of [ade-projects.md](ade-projects.md)); Needs you does
  its job. `adeSidebarSort` stays in `settings.json`'s shape, and any value reads as the project tree.
- **Ready to merge** is a check badge on the row's pull request icon (a branch icon when there is no pull request) and
  its spoken status, derived, not a status: DONE plus a worktree branch with commits its base does not have
  (`git rev-list --count <branch> --not <base>`, `AdeWorktrees.unmerged`). `AdeReadyToMerge` asks git off the FX
  thread for each done, unarchived chat with a worktree, branch and base, and remembers what it asked about (folder,
  branch, base, `updatedAt`): a chat is asked again only when its record changes (a turn ends), or when the window
  comes back to the front at most every 30 s (a merge made elsewhere). Never per frame, never per row.
- In a group, pinned chats come first, then the newest; the chats marked done come after the others of their pinned or
  unpinned run, still newest first (`IN_GROUP`).
- **Mark done** (G11 of [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md)): **Session: Mark Done or Not Done**
  (`ade.toggleDone`; the row menu, the Session menu, the palette) sets the record's `markedDone`. The row gets the
  `ade-session-done` class (its title and second line dimmed) and a ✓ before its title, and its accessible text ends
  with "Done". It is not archived and nothing stops: a session you have finished with stays in the list and goes down
  it. `SessionRecord.withStatus` clears it on WORKING or NEEDS_YOU, so a new turn or a question brings the session
  back. It lives in the catalog record (schema 3, below). A done top chat whose side session is not done still heads
  its family; with Hide done on it is muted, as a top chat shown only for a matching side session is.
- **Hide done** (`ade-hide-done`, the ✓ toggle after the filter box; **Session: Hide or Show Done Sessions**,
  `ade.toggleHideDone`) leaves the done chats out of the active view. A typed filter still finds them, and the
  archived view lists them; with every chat of the list done the empty text says so (`ade.sessions.allDone`). Kept in
  `ade-state.json` as `hideDoneSessions` (its schema 4 → 5, an identity step: absent, done sessions are listed).
- **No user sections.** Claude Code Desktop lets you make your own sidebar sections; here the projects are the sections
  and pin plus done cover what one would sort by (decision recorded in the G11 PR, adl to confirm).
- **Drag to a side** (G11): a row pressed and moved 6 px (`AdeSessionDrag.THRESHOLD`) is dragged inside the window (a
  mouse drag, not the platform's drag and drop, so Esc and tests work alike everywhere). Over the middle column
  `AdeSplitView.dropSideAt` names the side under the pointer, or the half of a closed split, and an unmanaged,
  mouse-transparent `ade-drop-target` overlay outlines it. A release there shows the chat on that side
  (`AdeSessions.showOn`); off it, or after Esc, nothing happens. A drop never reorders the list, moves a chat to another
  project or starts an agent. The press already selected the row, which showed it on the focused side; each side
  remembers the chat it showed before (`AdeChatSide.previousId`), so a drop on the other side gives the focused side
  back what it showed.
- **The sidebar's rows (P6, 2026-12-13;** [ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md),
  [ade-ui-design.md](ade-ui-design.md) "The sidebar's rows"**).** Each row is a state glyph first, then the title on
  up to two lines and a meta line under it; the actions show over the row's end under the pointer or on the
  keyboard's row. It replaced the 2026-12-10 row (title, a second line, a trailing cluster after Claude Code Desktop).
  - **The glyph** (`AdeRowIndicators`, `AdeRowMarks.leadOf`) sits in an 18-unit column at the row's left, so every
    title starts at one place. One glyph per row; the most important state wins, in this order: waiting on you (`!`
    in an amber dot), failed (`×` in a red dot), working (an open ring in the accent), checks failing (the pull
    request's icon with a red `×` badge), ready to merge (the icon, or a branch icon, with a violet check badge), the
    pull request's state (open, draft, merged, closed: GitHub's colours, each its own shape), unread (a blue dot),
    done (a muted check), idle (a hollow muted dot). A merged or closed pull request's failing checks are history and
    do not make it red. A chat marked done draws the done check, dimmed, unless it is waiting, failed or working.
    Clicking the pull request's icon selects the row and shows the PR pane (`Actions.showPr`), as before. The glyph's
    state, the pull request's words and the Auto-fix mark are said in the row's accessible text (ACC-05); each glyph
    has a tooltip.
  - **The title** wraps to two lines, then ends in "…" (`AdeSessionList.TitleLabel`). What fits a width is worked out
    once per words, width and font and remembered across rows (2,048 entries), so scrolling does not search for the
    cut on every layout. Bold when unread; the accessible text says "unread" (`ade.session.accessibleUnread`).
  - **The meta line** (`AdeSessionList.meta`) follows the state: working, the branch, `+N −M` (added green, removed in
    the muted ink, as Editora's Git views count them: a deletion is not a failure, ICON-18) and how long the turn has run (`0:41`, `12:41`, `1:02:03`, from the record's `updatedAt`,
    which a turn's start sets); with a pull request, "PR #12 · checks passing" (or failing, pending, merged, closed;
    "PR #12" alone before the window reads it); otherwise the branch and the age. The branch is cut in the middle past
    `BRANCH_MAX` (28) characters, whole in the line's tooltip (W12). A Needs you row starts with its place (the
    project or folder), as "from …" starts a side session's. The agent's name ends the line only while the rows
    listed use more than one agent (`manyAgents`, counted after the filter); with one agent it says nothing on any
    row.
  - **Live parts.** One shared one-second tick (`AdeSessionList.live`) runs only while the list shows and a chat
    works; it redraws only the working rows' meta lines on screen (`tickLive`, `liveDrawn`), never a row whole. The
    `+N −M` are read off the FX thread (`countsOn`, `AdeSideSessions.diffStat`, `git diff --numstat` against the
    base) for working chats in a worktree, two seconds after their writes go quiet (`filesChanged`, from the
    change-set hook in `AdeChatLifecycle`); a chat that stops working drops its counts. Nothing changed yet shows no
    counts, not "+0 −0".
  - **Row actions**: Pin (Unpin on a pinned row, drawn in the accent), Rename, Archive (Bring back in Archived) and
    "…" (the row's menu, at itself), icon buttons (`AdeChrome.ICON_BUTTON`) over the row's end, so the title neither
    re-wraps nor moves when they come. They show under the pointer and on the keyboard's row while the list shows its
    focus; they are out of the Tab order, and each name and tooltip says its chord (TBAR-03). The keys stay as they
    were: Enter, F2, Delete (archive), Ctrl+Alt+Shift+P (pin), the Menu key and Shift+F10; Backspace still archives
    nothing (W10). The buttons are made the first time a cell is hovered or focused, not in every cell.
  - **Pinned** rows sort first in their group, persisted in the catalog (`SessionRecord.pinned`); a pinned row shows a
    small muted pin at its end while its actions do not show, and its accessible text ends with "Pinned".
  - **The top** is an Active/Archived segmented control (the switch names the column; the "Sessions" heading went),
    then the filter, the hide-done check and New session (+). New session stays before the filter in Tab order, so
    Tab from the filter goes to the list (smoke F1).
  - **Project colour dots.** A project's or other folder's heading has an 8-unit dot in one of six theme tokens
    (`-ade-project-0` … `-ade-project-5` in app.css), picked from a hash of its path with any trailing separator
    removed (`AdeSessionList.colourOf`), so a project keeps its colour in every list and every run. The hues stay off
    the state colours, and each stands 3:1 off every bundled theme's grounds (`StyleContrastTest`).
- **The row's glyph, in detail** (`AdeRowIndicators`, `AdeRowMarks`):
  - **The pull request's icon**, a 16-unit line glyph after GitHub's octicons, stroked in a theme token: open
    (`git-pull-request`, `-ade-pr-open`, green), draft (`git-pull-request-draft`, `-ade-pr-draft`, the muted ink),
    merged (`git-merge`, `-ade-pr-merged`, purple), closed (`git-pull-request-closed`, `-ade-pr-closed`, red). Each
    has its own shape. Its tooltip and accessible name: "PR #12 · open · checks passing" (failing or pending when the
    checks say so); the row's accessible text ends with it. A click selects the row and shows the PR pane
    (`AdeSessionList.Actions.showPr`). No pull request: no icon. A check badge (`-state-violet`, the old ↑'s colour:
    ready to merge is not a verification, ICON-18) marks a chat ready to merge, on a branch icon when it has no pull
    request.
  - **Where the state comes from.** The window's `AdePrWatch` reads only the shown chat's pull request, on its own
    back-off; `AdeSessions` hands each snapshot to `AdeSessionList.prSeen`, which keeps it by chat id. No row asks a
    forge anything. A chat whose record names a pull request (`prNumber`) the window has not read yet shows the open
    glyph dashed in the muted ink, "not read in this window yet". A read under way or one that failed keeps what the
    row showed; a chat that leaves the catalog drops its entry. The cache lives as long as the window.
  - **One pull request per chat.** The record names one pull request, so the count Claude Code Desktop shows after
    the icon (more than one PR) never applies and is left out.
  - **The dot**: unread a filled blue dot (`-ade-dot-unread`), working an open ring in the accent, waiting on you ! in
    an amber dot (`-state-amber-emphasis`), failed × in a red dot (`-state-red-emphasis`), done a muted check, idle a
    hollow muted dot. Waiting on you, failed and working win over unread, which the bold title still says.
  - **Drawing.** A pull request or readiness change draws only the rows of the chats it concerns
    (`AdeSessionList.setPr`, `setReadyToMerge`); the list itself redraws no row for it (`rowsDrawn`, `rowsRedrawn`).
    The glyph has no timer of its own: the working ring pulses on the window's one motion clock, and a background
    chat's row flashes once when it finishes or begins waiting ([Motion](ade-ui-design.md#motion), P11).
  - The hues are ladders of the app theme's ground, as the Git olive and violet are; each stands 3:1 off the default
    and subtle grounds and a selected row in every bundled theme (`StyleContrastTest`).
- Typing a character in the list moves it and the focus to the filter (KEY_TYPED, so each key lands once; on
  KEY_PRESSED the first key came out twice, M6 check S14).
- The filter matches the title, folder, branch or project name, in any case; a project whose name matches shows all
  its chats, a typed filter opens every fold, and it searches All projects too. Typing a letter in the list moves to the filter.
  A chat the filter (or the archived view) hides stays shown in the middle column, and is selected again when the
  list shows it. Only a chat that leaves the catalog clears the middle column. A session that starts, or is selected
  from outside the list, clears a filter (and leaves a view) that hides it first (`AdeSessionList.selectNew`), so it is
  listed and selected, not the one selected before (UI/UX review 2026-12-11, V4).
- **Active / Archived**, a two-segment switch at the top (decision 5 of the UI/UX review 2026-12-11, W9; it was a
  **Show archived** check box at the foot, which read as "add the archived ones"): Archived lists the archived chats
  instead of the active ones, and **Needs you** stays on top in both views, so a session waiting on you never goes
  from view. One segment is always on; **Session: Show Archived** (`ade.showArchived`) flips it.
- Keys: Enter opens, F2 renames, Delete (⌘⌫ on macOS, Finder's Move to Trash) archives (or deletes an archived chat),
  and Up/Down skip the headings. Backspace follows the letters typed, which went to the filter: it takes the filter's
  last one off and never archives (UI/UX review 2026-12-11, W10). The context menu has the same actions plus Pin and
  Mark unread.
- **Go to Session digits** (W13): `Ctrl+1…9` count the chat rows as listed, and projects sort by activity, so the
  row behind a digit moves. Holding the chords' modifiers alone for 400 ms (`AdeSessionList.digitDelay`; read from the
  keymap's chord for `ade.goToSession1`, so `Ctrl` or `⌘`) shows 1–9 on the first nine chat rows; any other key, a
  release or the window losing the focus hides them. Only the digit label of each row on screen is drawn again.
- Tab into the list puts the keyboard on the first chat, not a heading. From the keyboard the focused row is
  outlined; the selection alone does not show that the list has focus.

**New session** asks for a **Project**: the IDE's projects by name in the sidebar's order, the other folders, then
none (a private folder); **Other folder…** picks another, and a project whose folder is gone holds Start. It opens
on the project of the row the sidebar has the keys on, else the shown chat's, else the window's, else the first; from
a heading (its **+**, New Session Here, or the New session chord there) the keys start in First prompt.

**Window ▸ Open ADE** and `editora --ade --project X` open the ADE on that project: its heading unfolded, the chat
shown kept when it is the project's, else its newest chat selected, else its heading (`AdeSessions.openOnProject`,
after the catalog's first listing). The IDE's Chats column heading says **N in ADE** for the window's project; the
link does the same.

Selecting a chat never starts an agent. A chat with no live session is shown read-only from its transcript log
(`AdePastChat`; see "Transcript log"), with its title and an **Open** button over it and the composer under it. Open
(or Enter), or a prompt sent from the composer, resumes it with `AgentSession.resume`; the prompt is sent once it is
back. The folder's trust prompt comes first, as in the IDE. An agent that offers `session/load` (it says
`loadSession` at `initialize`) is asked to load the chat, which replays it, so its earlier turns come back. Others
are asked to `session/resume`, which only reopens it. The Claude Code CLI wrapper says `loadSession` when it keeps
chats to replay (ADE review 2026-12-10, L2).

The sidebar's toggle keeps the IDE's command id, `agent.toggleChats`, so one chord serves both windows. In the ADE it
is titled **Toggle Sessions List**, after the sidebar's heading.

## The session header

One row over the shown session's transcript (`AdeSessionHeader`), since P9 of the redesign the one place that names
the session ([ade-ui-design.md](ade-ui-design.md#the-session-header) has the parts and a picture): the title, edited
in place (a click, Enter, Space or F2; Enter saves through `Host.rename`, as a title set by hand; Esc cancels), the
breadcrumb chip, the state pill (`AdeStatePill`), the usage ring (`AdeUsageRing`, from `AdePlanUsage.ring`), Review
with its badge, and **⋯**.

- **A worktree session**: the breadcrumb says `project · branch ← base`. The header counts +N −M: lines added and
  removed against the base, uncommitted files included, and the files they are in. It is the same comparison as the
  Diff pane's branch scope (`GitService.workingChanges`), so the numbers match what Review shows. Review's badge is
  the number of files; the +N −M are in its tooltip and the header's accessible text.
  Both read with `skipLanded` (`ChangesBase(base, true, true)`, `AdeSessionHeader.countedFrom`): after a squash or a
  cherry-pick the branch's commits are still not in the base as commits, though their changes are, so a file whose
  text the base's tip already has is left out: `+0 −0` until there is new work (M6 smoke S12).
- **A project-folder session**: the breadcrumb says `project · branch`, the branch checked out there.

The breadcrumb's tooltip says where the session works ("Worktree on agent/x, cut from main."), which the worktree flow
no longer leaves in the echo area: the line goes to the Message Log alone (`AdeWindow.Echo.note`). The breadcrumb opens
the **Branch** menu: **Copy Branch Name** (`ade.session.copyBranch`; it was the branch link, which copied the name, and
the echo area says so through `Host.copy`), **Commit…** (`ade.commit`, on every session:
[ade-worktrees.md](ade-worktrees.md#commit)), Merge into Base, Cherry-pick onto Base, Push, **Open PR…**
(`ade.openPr`), **Fix Checks** (`ade.pr.fixChecks`, shown only while a check of the session's pull request fails:
`Host.checksFailing`, read as the menu opens), Hand Off to Project Folder and Open in IDE on a worktree session, and
Copy Branch Name, Commit…, Hand Off to Worktree and Open in IDE on a project-folder session. **Review**
(`ade.session.review`) shows the Diff pane. **⋯** holds every action of the header: Rename Session (tagged with
`ade.renameSession`, but it edits the title in place), Review, the Branch menu as a submenu, the Chapters (the
transcript's chapter list, as a submenu), the parent and the side sessions, **Add Folder…** and **Tools and MCP
Servers…**. Each row is tagged with its command (MENU-05). The ways back and Hand off are in
[ade-worktrees.md](ade-worktrees.md). After a merge, squash or cherry-pick, the header adds a muted note (not green: it
is not a pass, ICON-18): "Merged into main", "Squashed into main" or "Cherry-picked onto main".

The state pill reads the record's status. A working session's clock counts from the record's `updatedAt` when the
header first sees it working (a turn's start writes the record) and keeps that start while the same session stays
working; it ticks once a second only while the header shows a working session, and changes only its own label (a
`SteadyLabelBox`), so the header is not laid out again per tick (`AdeOneHeaderFxTest.theClockLaysOutItsLabelAloneNotTheHeader`).

A row that cannot act now is grayed with the reason (KBD-04): the none-open, no-worktree, turn-running, wrong-way,
agent-cannot-move and already-under-way refusals come from one place, `AdeHeaderActions.reason` (and
`AdeHeaderActions.reasonFor`, the same for a session the focused side may not show: a recap button's). Open PR is
grayed while the session has a pull request, and Fix Checks while it has none or none of its checks failed
(`AdeSessions.prReason`). The Branch menu
asks it as it opens (`RowReasons.set`); the window's Session menu and the command palette ask it through
`Content.unavailable`, the same sentence-giving hook the transcript cards' commands use, which `AdeChrome.menus` hands
to the menu bar (`MainMenuBar.setMoreReasons`). A grayed Session row chosen anyway says "command: reason" in the echo
area instead of running; the command run another way says the reason itself. On the macOS system menu bar the rows
are only disabled.

The title wins the width (review of #2380): it keeps `TITLE_SHARE` (40 %) of the row, or its whole text when that is
shorter, before the breadcrumb gets any. The breadcrumb's text is cut to what is left (`AdeSessionHeader.crumbFits`):
the branch cut in the middle down to 12 characters, then without `← base`, then the branch alone. The layout pass sizes
the chip to that text and gives the title the rest, so the box never shrinks the parts alike (which cut the chip to
"…"). When the header is narrower still (a split view's side, a small window) its parts give way in this order: the
merged note, the usage ring, the side sessions and the parent, then Review (still in ⋯). The state pill and ⋯ always
stay, and the header's minimum width keeps them, so a narrow side never clips them. The counts take no focus: the header's accessible text says them after where the session works.

The counts are read off the FX thread through the folder's project services, never per event:

- when the chat is shown, when its turn ends, and when its change sets record a write (`AgentChangeSets.
  setOnChanged`);
- the first trigger starts an 800 ms timer and the ones until it fires join that read, so a burst of writes is one
  read, and a long run of them reads at most once per 800 ms;
- a read while one runs is not started; the running one is read again when it ends, and an answer for a chat that is
  no longer shown is dropped (a generation counter).

The header is part of the transcript's region: the region cycle (`window.other`) enters the transcript itself
(`Content.centerEntry(target)`), not the header. With the split view open each side has its own header, and the cycle
enters each side at its transcript.

The centre column's top is a `VBox` (`ade-center-top`) that holds the header and, under it, the PR and checks banner
(`AdePrBanner`, docs/ade-side-panes.md). The banner carries the pull request's state, so the header's slot for it
(`AdeSessionHeader.prSlot()`, on the right before Review) stays empty: it is kept for a compact chip should the banner
ever be folded into the header.

## More folders

A session's **extra folders** (gap G16; `AdeSessionFolders`): absolute paths the agent works in beside its own folder,
kept in the record's optional `extraFolders` (no schema bump, as `autofix`, D10: an older build drops them on its next
write). New session's **Extra folders** row adds them (`AdeNewSessionDialog.Request.extraFolders`); the header's Branch
menu and the Session menu's Agent submenu have **Add Folder…** (`ade.session.addFolder`, a directory chooser) and
**Remove Folder…** (`ade.session.removeFolder`, a QuickOpen picker of the extra folders). The header's project tooltip lists them
(`AdeSessionFolders.projectTip`).

- **Trust.** Add Folder… asks to trust the folder at once, with the same question as for a session's folder
  (`AdeChatOwner.trust`); New session's are asked as the agent starts (`AdeChatOwner.extraFolders`), and one the user
  does not trust is left out of that start.
- **How the agent gets them.** `AgentCoordinator.Ops.extraFolders` → `session/new` / `session/load`'s
  `additionalDirectories` (`AcpJson.withAdditionalDirectories`, an ACP field an agent that does not know it ignores) →
  Editora's Claude Code adapter (`ClaudeCodeAgent.addDirs`, absolute paths only) → `--add-dir <folder>` per folder
  (`ClaudeCli.Launch.addDirs`). The CLI (2.1.332, checked) has no control request that adds a folder to a running
  session, so a change takes effect when the agent next starts: an idle live session is released at once
  (`AdeSessions.restartForFolders`; it resumes from its session file on the next prompt, with the new folders), a busy
  one after its turn ends.
- **Other agents.** ACP has no way to give an agent more folders, and no agent advertises one, so the commands are
  grayed for any agent but the Claude Code CLI, saying so (`AdeSessionFolders.whyNot`), and for a session whose agent
  runs in an IDE window. The Claude Code ACP adapter (`claude-agent-acp`) is grayed too: it is another program, which
  Editora does not start with `--add-dir`.

## Tools and MCP servers

The header's Branch menu, the Session menu's Agent submenu and the palette (`ade.session.tools`) open the **Tools**
popover (gap G17; `AdeMcpServers`) under the session header:

- **Editora's own tools**, first: built into the Editora Agent; given as the `editora` server; off in Settings; or off
  because the MCP server is (`AdeSessionFoldersHost.Tools.editoraLine`).
- **The agent's MCP servers**, as the agent reports them, each with its state: connected, connecting, failed (the
  error as the tooltip and in the spoken text), needs sign-in, off. Editora asks through its ACP extension method
  `_editora/mcp_status` (`AcpJson.MCP_STATUS`); its Claude Code adapter answers with the CLI's `mcp_status` control
  request. Other agents answer "method not found", and the popover says the agent does not report its servers over ACP.
  A stopped agent is not asked: its servers show once it starts.
- **Off and on**, for Claude Code only: a switch per server, `_editora/mcp_toggle` → the CLI's `mcp_toggle`. The CLI
  keeps the choice per folder (in `~/.claude.json`, `projects[<folder>].disabledMcpServers`), so it holds for the
  folder's later sessions too; the popover says so. After a switch the list is read again; a refusal puts the switch
  back and says why.

## Standing instructions

Every session's agent gets the user's standing instructions (docs/ade-harness-wants.md, H2;
`com.editora.agent.StandingInstructions`): `agent.md` in Editora's config folder (every project), then the session
folder's `.editora/agent.md` (the project's, committed with it), each with HTML comments removed and cut at 10,000
characters, each under a line saying whose it is (where they differ, the user's win). For the Claude Code CLI, which
reads `CLAUDE.md` but not `AGENTS.md`, a line pointing at `AGENTS.md` follows when the folder has one and no `CLAUDE.md`.

They are read off the FX thread as a session opens or resumes (`AgentCoordinator.Ops.standingInstructions`, which the
ADE's `AdeChatPlace` answers; the IDE window's panel sends none) and delivered by what the agent says at `initialize`:

- **`_meta.editora.instructions: true`** (the Claude Code CLI adapter, the Editora Agent): `AcpClient.instructions`
  sends the text as `_meta.editora.instructions` on `session/new` and on every resume or load. The CLI adapter adds it
  to the `--append-system-prompt-file` text, after the ask to prefer Editora's tools; the Editora Agent puts it at the
  end of its system prompt (`SystemPrompt.withStanding`). An edit reaches the next session or resume.
- **Any other agent**: ahead of the session's first prompt alone, inside `<standing_instructions>` tags
  (`AgentSession.withInstructions`). A resumed chat has them in its conversation already, and a fork has them in the
  conversation it copies, so neither is sent them again.

The palette's **ADE: Edit Standing Instructions** (`ade.editInstructions`, `AdeSwitches`) makes `agent.md` from a
template that is all one HTML comment (so it says nothing until written in) when there is none, then opens it in the
IDE window used last, or the no-project window.

## Attention

UX items 2, 13, 14 and 16 of [ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md).

- **Next waiting** (`ade.nextWaiting`): the next chat in the list's order, after the one selected and round to the
  start, that waits on you. A chat whose transcript this window holds counts only while a request is still unanswered
  there, since the catalog hears an answer a moment after the transcript does. None: the echo area says so.
- **Auto-advance** (`adeAutoAdvance`, on by default): when the shown chat's permission is answered (here or from an
  IDE window) and it has no other request pending, the next chat waiting on you is shown, and the echo area says
  which, with a **Turn off auto-advance** link that sets `adeAutoAdvance` off and saves it
  (`AdeAttention.turnOffAutoAdvance`; ADE UI/UX review 2026-12-11, W4). A question an agent asks reaches the ADE as a permission request, so it moves on the same way. The keyboard
  goes to the composer: a permission card never takes the focus, and its chords answer it from there. Only an
  answer given while the chat is shown moves on: showing a chat replays its kept history into the view that follows
  its turns, and those replayed events (answered requests, the last turn's end) act on nothing (`followBusy`'s
  `replaying` guard; ADE full review 2026-12-10, T1 and T2).
- **Ctrl+1…9** (`ade.goToSession1` … `9`): the Nth chat as the list shows it now, headings not counted.
- **Waiting count** (W5 of the UI/UX review): `AdeAttention.waiting()` counts the listed chats, archived ones left
  out, that Next waiting would visit; `AdeSessions.listed` refreshes it and `AdeWindow.Content.waiting()` hands it to
  the window. `AdeController` shows it as the header's amber **⚠ N waiting** pill (`.ade-needs-you-pill`, running
  `ade.nextWaiting`, its tooltip naming the chord) and leads the window title with *(N waiting)*
  (`ade.windowTitle.waiting`), so the taskbar says it with the window behind others. Nothing at none.
- **The app icon's badge** (`badge.AppBadge`), as Claude Code Desktop shows it: the waiting count of every ADE
  window together on the app's dock or taskbar icon. `AdeController.showWaiting` reports its window's count, and
  `gone` takes it off when the window closes or the app quits. The OS is called only when the total changes, and the
  calls are bound on the first count, so a run where nothing waits pays nothing.
  - **Linux**: the `com.canonical.Unity.LauncherEntry.Update` signal (`count`, `count-visible`) for
    `application://editora-Editora.desktop`, the installed package's entry, which the running window is bound to by
    its `StartupWMClass` (`-Deditora.desktopId=` names another). Ubuntu's dock, Dash to Dock, KDE's task manager and
    Plank draw it; plain GNOME Shell draws none. Sent through libsystemd's sd-bus with FFM (`LinuxLauncherEntry`), on
    a connection opened once on the badge's own thread and kept: a dock files a badge under its sender's bus name and
    drops it when that name goes (Dash to Dock's `launcherAPI.js`), so a one-off `gdbus emit` would never show, and
    a kept connection takes the badge with it however the app ends.
  - **macOS**: `[[NSApp dockTile] setBadgeLabel:]` through the Objective-C runtime with FFM (`MacDockBadge`), on the
    FX thread, which is AppKit's main thread; "99+" past 99. AWT runs headless here, so `java.awt.Taskbar` cannot.
    Not yet run on a Mac.
  - **Windows** has no number on a taskbar button. When a window's count grows while it is not in front, its button
    flashes until it is (`FlashWindowEx` with `FLASHW_TRAY | FLASHW_TIMERNOFG`, `WindowsTaskbarFlash`; the HWND is
    Glass's, found by the window's title). The title's *(N waiting)* is the number there.
  - A failed call never reaches the window: it is logged once at INFO, and the icon shows nothing. The tests run with
    `editora.appBadge=off` (pom.xml), so no test badges the developer's dock; `AppBadgeTest` drives a fake OS.
- **Notifications**: for the chats the ADE runs, a desktop notification when one starts waiting on you (once per
  wait), looks stuck (H7, `AgentAttention.Notice.LOOKS_STUCK`, under `adeNotifyNeedsYou`), ends its turn, or fails.
  Each kind has its own setting (`adeNotifyNeedsYou`, `adeNotifyDone`, `adeNotifyFailed`): `off`, `notViewing` (the
  default: unless the ADE window has the focus and shows that chat, on either side of the split) or `always`
  (`AgentAttention.Mode`, `AgentAttention.posts`). H12 narrows Done: under `notViewing` a finished turn posts only
  when its last reply ends by asking something (`AgentAttention.asksSomething`: the last character, markdown
  emphasis, quotes and brackets taken off, is `?`, `？` or `؟`), and says so ("asks you something"); `always` still
  posts every finished turn. No new setting value, so no config migration: the Done row's `notViewing` label says
  the new rule. They go through
  `AdeAttention.poster`, `DesktopNotifier.post(title, body, action, clicked)`, which reports a click where the
  platform can: Linux's `notify-send --action=default=… --wait` (libnotify 0.7.10 and later, found from its `--help`
  once), which prints `default` when clicked; Windows's toast, whose PowerShell waits for its `Activated` event. Both
  wait up to ten minutes on a thread of their own. macOS's `osascript`, `gdbus` and an older `notify-send` report no
  click: the notification is posted as before. A click brings the window forward (shown if hidden in the tray,
  deiconified, to the front) on the chat (`AdeAttention.openFromNotification`). The tray icon ([ade-tray.md](ade-tray.md))
  posts none: Pauta's TRAY-09 keeps every notification `DesktopNotifier`'s. The IDE's two-argument `DesktopNotifier.post` is unchanged. A chat an
  IDE window runs is that window's to notify about, as before (`agentNotify`), so nothing is posted twice. Settings ▸
  AI Agent ▸ ADE sessions has the seven rows (the notices, auto-advance, keep-awake, and since G14 the branch prefix
  of a new worktree, `adeBranchPrefix`, and archive on merge, `adeArchiveOnMerge`), and both palettes have
  `ade.changeSetting`: the ADE's through `AdeSwitches`, a picker of `SettingCommands.ade()`. The branch prefix is a
  typed value: the ADE's palette asks for it in a card, the value in force filled in, and refuses one that cannot
  start a Git branch name (`GitRefNames.prefixProblem`, the Settings row's red field too).
- **Looks stuck** (H7 of the ADE harness plan, `docs/ade-harness-wants.md`, #2416): an agent going round in circles waits on you
  too. `agent.LoopWatch` is the rule, pure: the same call (the same tool and arguments, `LoopWatch.callKey`) three
  times among the last 20, the same call failing three times, or 20 calls in a row that changed no file and read no
  file not read before. A call that changed a file is never a repeat. The ADE feeds one per running chat
  (`AdeLooksStuck`) from its agent's live `tool_call` and `tool_call_update` updates (`AgentSession.Place.toolCall`,
  not a replay, not a subagent's; the Editora Agent keeps its own guard in `harness/Endurance`, which shares the key,
  the thresholds and the note's words). A call is judged when it ends (`completed` or `failed`); its title, kind,
  command, paths and arguments are merged from all its updates first, since some agents send the arguments after
  they open the call. The arguments are a fingerprint (`AcpJson.Update.input`: `rawInput`'s hash), not the text. The
  ADE stops nothing by itself. The chat's row shows as waiting on you with "Looks stuck" leading its meta line
  (`AdeSessionList.setStuck`, a set beside the trust question's `asking`: nothing is written to the record), counts in
  the waiting count and Next waiting, and its decision dock shows a card while no request waits there
  (`AdeDecisionDock.Stuck`): **Nudge** sends `LoopWatch.note(rule)` into the turn where the agent takes a message
  during one (the Claude Code CLI's steer, `AdeChatActions.nudge`) and queues it as the next prompt for any other ACP
  agent; **Let it run** hides the card and starts the watch again; **Stop** stops the turn, as Stop does. The card
  blocks nothing: text written in the composer goes to the agent as usual (`AdeDecisionDock.blocks`). A turn's start
  or end drops the watch. Cost: a ring of 20 calls and the calls not ended yet (at most 64) per running chat, work
  per tool call update only, never per streamed chunk. Turning stuck posts a notification and is counted (H12,
  `AdeLooksStuck.Host.began`).
- **Since you left** (H12): a chat that stops being shown on a side (`AdeSessions.leave`, from `showChat` and
  `detachView`) keeps the prompt turn it was at and whether it ran (`AdeChat.awayTurn`, `awayBusy`). Shown again,
  `AdeSinceYouLeft.since` reads its transcript once: the turns that ended since (the one running when it was left
  counts once it ends), the distinct files of their `TurnFiles` (a turn whose `TurnFiles` has not landed yet, its
  files still being read off the FX thread, counts by its `TurnSummary`'s file count), the newest finished turn's
  chip (H6, `AdeTurnEvidence.latest`), a turn still running, and what waits (a permission or question, a plan, Looks
  stuck, a failed last turn). When any of that is there, one line (`ade-since-you-left`) goes in the side's `top` box under
  its header; × drops it, and so do the next turn's start (`followBusy`) and leaving the chat. The baseline is
  forgotten once shown, so the line says only what is new.
- **Attention counts** (H12, D7): `session.AttentionStats`, one per config folder, counts per ISO week how many
  times a session began waiting on you (`ASKED`, from `AgentSession.Place.activity`) and for how long
  (`WAITED_MILLIS`), the turns stopped while running (`AdeChatLifecycle.stop`), the rewinds that put everything back
  (`AdeRewind.Host.applied`), the turns that ended "Not verified" (worked out once at the turn's end from the
  transcript, `AdeChatLifecycle.countEvidence`) and the turns that began looking stuck. One file per week,
  `<config>/attention/2026-W51.json`, read and written on a virtual thread of its own (a write queued at most once
  per week at a time; a count that arrives before the read is added to what it finds); weeks older than 26 are
  pruned. The Activity tab shows this week's six counts over last week's in a row of cards
  (`ActivityPane.showAttention`, read from memory on each sample), hidden until anything was counted. Nothing
  leaves the machine, and the counts are not in Copy Report.
- **Settings** (W4): View ▸ Settings… (`view.settings`) opens the Settings window of the IDE window used last on AI
  Agent, scrolled to the ADE sessions card (`SettingsWindow.showAdeSessions`). With no IDE window open it runs
  `ade.changeSetting` at once and the echo area links to an IDE window's Settings (`AdeWindow.Host.showAdeSettingsInIde`,
  which opens one).

### Keeping the machine awake

`KeepAwake` counts what works: each ADE chat while its turn runs (`busyChanged`), and each IDE window while its agent
is WORKING (`AgentOpsHost.agentActivity`). The first to start calls `KeepAwake.inhibitor.hold(true)`, the last to
stop `hold(false)`. The inhibitor is `power/SleepInhibitor.forCurrentOs()`, which asks the OS through the JDK's
foreign-function API (no new dependency):

- **Linux** (`LinuxSleepLock`): a logind inhibitor lock,
  `org.freedesktop.login1.Manager.Inhibit("sleep:idle", "Editora", "An agent is working", "block")` on the system
  bus through libsystemd's sd-bus (`libsystemd.so.0`). logind answers with a file descriptor and holds the lock while
  it is open: Editora keeps a close-on-exec copy (so a terminal or agent it starts does not inherit the lock) and
  closes it to release. `systemd-inhibit --list` shows the lock while it is held. Without libsystemd, a system bus or
  logind (some containers, WSL), or where polkit refuses, nothing is held.
- **macOS** (`MacSleepLock`): `IOPMAssertionCreateWithName(kIOPMAssertionTypePreventUserIdleSystemSleep,
  kIOPMAssertionLevelOn, "Editora: an agent is working", &id)` from IOKit, released by `IOPMAssertionRelease(id)`.
  `pmset -g assertions` lists it.
- **Windows** (`WindowsSleepLock`): `SetThreadExecutionState(ES_CONTINUOUS | ES_SYSTEM_REQUIRED)` from kernel32,
  then `ES_CONTINUOUS` alone to release. `powercfg /requests` lists it under SYSTEM.

Every OS call runs on one long-lived daemon thread, `editora-keep-awake`: Windows keeps the state per thread (and
drops it when the thread ends), and a D-Bus round trip has no place on the FX thread. `hold` returns at once. The
calls are bound on the first hold, so startup pays nothing. A call that fails never reaches a session: the first
failure is logged once at INFO (later ones at FINE) and the machine is simply not held; a library that is missing is
not looked for again. The tests run with `-Deditora.keepAwake=off`, which holds nothing. The native access this needs
is granted to the `com.editora` module by the launchers' `--enable-native-access` (the tests run on the class path,
which already has it).

None of them keeps a closed laptop lid from sleeping, the display may still turn off, and none is held while no turn
runs. A process that ends lets go of all three. The ADE's chats hold it only while `adeKeepAwake` is on (the default;
Settings ▸ AI Agent ▸ ADE sessions, `ade.changeSetting`; settings schema 216, ADE UI/UX review 2026-12-11, W4):
`AdeSessions.holdAwake` asks on each busy change and again on every settings change, so turning it off mid-turn lets
go at once. The IDE windows' hold is unchanged.

## The transcript and the composer

A shown chat is an `AdeTranscript` (see [ade-transcript.md](ade-transcript.md)) over the chat's `TranscriptModel`,
with the composer under it.

- Enter sends. Shift+Enter adds a line. Esc stops a running turn.
- **The bar inside the card** (P4, [ade-ui-design.md](ade-ui-design.md#composer)) holds + (Attach files…, Attach
  image…, Mention a file), the place chip before the first prompt, the agent's chip, the model, mode and effort chips,
  the context ring and the one round button (Send, Stop, Queue). Where it is short (a side pane open, a split view
  side), the agent's chip is hidden (`AdeComposer.Bar`, Windows smoke 2026-12-11, L3); the chat's sidebar row names
  the agent too. Nothing else gives way and nothing is cut short; the chip comes back once there is room.
- **A draft per chat.** What the composer holds belongs to the chat shown: showing another chat (or none) keeps it
  with its chat, and showing that chat again puts it back (`AdeSessions.keepDraft` / `restoreDraft`). A side the split
  view closes keeps its draft the same way. Drafts last for the window's life; they are not stored in the record
  (M6 smoke S1).
- The first prompt titles an untitled chat. An untitled chat is stored with a blank title and shown as
  "Untitled" in the language of the day.
- A Retry (on a failed turn's card) while another turn runs sends nothing: one prompt at a time per chat. The
  composer's Send queues instead (see "The prompt queue" below).
- While a turn runs, the record is WORKING. A permission request makes it NEEDS_YOU. The turn ends as DONE, FAILED
  or IDLE (stopped). A chat that is not shown when its turn ends is marked unread.
- A link in the transcript opens the file in an IDE window for its project (`WindowManager.openInIde`), opening
  one if needed.
- **Allow**, **Allow for This Session** and **Reject** answer the shown chat's pending permission. The card is the
  IDE's, with its scope menu (Allow once, Allow for this session, Always allow in this project; a suggested command
  prefix; a compact preview of a change; ↑ ↓ Enter Esc): see "Permissions" in
  [subsystems/ai.md](subsystems/ai.md). A session's "this session" answers are its own; an ADE chat and an IDE chat
  in the same project share the project's "Always" rules.

### Turn evidence

H6 of the harness plan (docs/ade-harness-wants.md; decision D5: mark the turn, draft a message, never send or block).
When a turn ends, `AdeTranscript.closeTurn` hands its work's tool calls (their final, merged state) and its last
reply to `TurnEvidence.of` (`com.editora.session`, pure), once per finished turn; nothing of it runs per streamed
chunk or per tool update. A replayed log does the same at each turn's end.

- **Code changed**: a call of kind `edit`, `delete` or `move` that did not fail, or one of Editora's MCP editing
  tools (`edit_buffer`, `propose_edit`, and the Editora Agent's `write_file`, `edit_file`, `rename_symbol`), on a file
  that is not documentation (`.md`, `.txt`, `.rst`, `.adoc`, README, CHANGELOG, LICENSE …). An edit naming no file
  counts as code. A Bash edit (`sed -i`) is not seen.
- **A check**: a finished `execute` call whose command, part by part (`cd app && npm test | tail`), runs a build,
  test or type check (`mvn test|verify|install|package|compile`, `gradle test|build|check`, `npm|pnpm|yarn|bun
  test|build|lint|typecheck`, `npx tsc|jest|vitest`, `pytest`, `python -m pytest`, `go test|build|vet`, `cargo
  test|build|check|clippy`, `make [test|check|build]`, `dotnet test|build`, `tsc`, `mypy`, …); Editora's
  `test_results` and `get_diagnostics` (or the Editora Agent's `run_tests`, `test_results`, `diagnostics`); and the
  browser tools that look at the page (`browser_screenshot`, `browser_read`, `browser_console`, `browser_find`). A
  check fails when its call failed (the CLI marks a non-zero exit so), or its output says so: an exit code, `BUILD
  FAILURE`, `Tests run: …, Failures: 1`, `--- FAIL`, `N failed`, a test result's failed or errored count, an error
  diagnostic. A test result with no finished run is no check.
- **The chip** (`AdeTurnEvidence.chip`, on the turn's `AdeTranscriptEntry.Footer`): **Checked** when the last check
  after the last code edit passed, **Checks failed** when it failed, **Not verified** when there was none. No chip
  for no change or documentation only. Its tooltip names the check. Each state has a glyph (✓ ✗ ○) as well as its
  colour (ACC-05); green and red are the success and danger tokens.
- **A claim**: a sentence near the end of the last reply that says tests pass, the build is green, or the work is
  fixed, done, resolved, verified or works, with no "not", "never", "cannot" or "n't" in it. English only, the
  language agents answer in by default. A claim under Checks failed or Not verified (`Verdict.attention`) draws the
  chip in the accent (`:claimed`) and the recap shows **Ask the Agent to verify** (`AdeTurnCards.verifyOffered`). It
  drafts `ade.evidence.verifyPrompt` (or `verifyFailedPrompt`, naming the failed check) into the composer through
  `AdeTurnCards.setOnDraft`, which the ADE wires to the composer as the recap's own drafts are; it never sends. The
  command `ade.turn.askToVerify` (palette only) presses it, grayed with a reason while it is not offered. The next
  prompt takes the offer away; the chip stays on its turn.
- **Not done yet**: the standing instructions (H2) are to tell agents that the chip exists; a subagent's own calls
  are not read (its card stands for them); coverage (T2 of docs/ade-ide-tools.md) is the other half of "verified".

### What the composer shares with the IDE panel

The ADE composer and the IDE's agent panel share their prompt helpers, `AgentPromptAssist` (ADE review 2026-12-10, U4):

- **`@` mentions.** `@` lists the chat folder's Git changes, then its files and symbols (`AdeMentions`). The ADE has
  no project index, so the folder is walked with the index's own walker (`IndexCoordinator.walk`, `.gitignore`
  honoured, 50,000 files at most) the first time `@` is typed for it, off the FX thread, and searched with the IDE's
  ranking (`AgentCoordinator.indexMentions`). A walk answers for 30 s; the next `@` after that walks the folder again
  while the old rows answer. A chosen row is a chip over the field; Backspace in an empty field takes the last off.
  While a folder's first walk runs, the list's last row says "Finding files in {folder}…"; a session with no folder
  says to attach files instead (`AdeMentions.note`, `AgentPromptAssist.setMentionNote`; UI/UX review 2026-12-11, C18).
  Choosing such a note row closes the list and attaches nothing.
- **Attachments.** **+ → Attach files…** (a file picker) or **Attach image…** (images only), a paste of files or of a picture, and a drop on the field add a chip.
  What a prompt attaches goes as the IDE's does (`AgentCoordinator.readAttachments`, off the FX thread in
  `AdeChatPlace.attachments`): a file or a symbol as a link the agent reads, a picture as an image when the agent
  takes images, the Git changes as text. The prompt's card says what went with it ("Attached: …"). Chips not sent
  belong to their chat, as its draft does.
- **`/` commands.** `/` lists Editora's own rows first, each running the ADE window's command
  (`AdeChatActions.OWN_SLASH`: `/new`, `/side`, `/model`, `/mode`, `/review`, `/undo`, `/rewind`, `/copy`), then the
  agent's own commands (ACP `available_commands_update`, read from the chat's `AgentSession`), a name Editora's rows
  already use left out. The IDE panel's `/agent` and `/history` are not offered: the ADE has no way to carry them
  out. Until the agent has offered commands, the last row says why: it has not started (a closed session, an agent
  starting) or it is up and has offered none yet (`AdeChatActions.slashNote`; UI/UX review 2026-12-11, C15). The IDE
  panel's list is unchanged.
- **Height.** The field starts three rows tall and grows with its text, up to 40 % of its column
  (`AdeComposer.rowsFor`, C17). It hears the height of the text's paragraphs, which changes only when a line is
  gained or lost, and its column's height; nothing runs per key.
- **History.** ↑ in an empty field (or at its start) and ↓ at its end walk the chat's own prompts, read from its
  transcript, so each chat, and each side of the split view, has its own.

### The prompt queue

While a turn runs, Send queues the prompt (decision 3 of the 2026-12-10 review) in the chat's queue
(`AdeChatActions.queue`), shown as rows over the field: the text (or its attachments), **Send now**, **Edit** and
**Remove**. As the turn ends (`Busy(false)` in the transcript) the first queued prompt goes, one turn each, in order.

- **Send now** stops the running turn and sends that prompt first. ACP has no way to add to a turn that runs, so for
  an ACP agent "steering" is stop-and-send: the agent sees the stopped turn and then the new prompt. Its tooltip says
  so (`ade.queue.sendNow.betweenTurns`) for any agent but the Claude Code CLI.
- **Send during turn** (G4, the Claude Code CLI only: `AcpClient.steers()`, from `agentCapabilities._meta.editora.steer`
  at `initialize`) shows on a row while a turn runs (`AdeComposer.setBusy` shows and hides it). It takes the prompt off
  the queue and sends it into the turn (`AdeChatLifecycle.steer` → `AgentSession.steer` → `AcpClient.steer`, Editora's
  `_editora/session/steer` method): `ClaudeCodeAgent` writes it to the CLI's stdin at once, under a uuid the ADE gave
  it (`_meta.editora.messageId`). The transcript shows it at once as a `UserPrompt` with `duringTurn` (a caption "Sent
  during the turn"; it joins the running turn's number, starts none, and has no ↶). Attachments and mentions are read
  as a prompt's are. The CLI (2.1.332, recorded in `steer.jsonl` and `steer-queued.jsonl`) either folds it into the
  running turn at its next step (one `result` naming both messages in `user_message_uuids`) or runs it as a turn of
  its own right after (a second `result`); the agent keeps the ACP turn open until every message written for it is
  answered (`Chat.awaiting`), so the reply binds to the turn the ADE shows. A turn that ended before the write is
  refused (`No turn is running`): the prompt goes back to the front of the queue and is sent as the next turn.
- **Enter during a turn** follows the setting `adeEnterDuringTurn` (Settings → AI → ADE, "While a turn runs, Enter":
  `queue`, the default, or `steer`; schema 218): with `steer`, Send in a Claude Code session sends into the turn as
  **Send during turn** does, and Send's tooltip says so (`ade.composer.steer.tooltip`). Other agents always queue.
- **Stop pauses the queue** (decision 1 of the UI/UX review of 2026-12-11, C14). Stop, Esc and **Session: Stop** call
  `AdeChatActions.pause` before stopping the turn: the rows stay under "Queue paused" and nothing is sent as the
  stopped turn ends. A turn that fails pauses the queue too (the `Failure` event, heard just after the turn's
  `Busy(false)`). **Send now** on a row sends it and goes on with the rest; a prompt sent or queued from the composer
  (`AdeComposer.setAfterSend`, `setOnQueue`) goes first and the queue follows it (`AdeChatActions.resume`, which
  waits for that prompt's turn to start and end when the agent is still resuming). While prompts wait, Stop's tooltip
  says the queue pauses.
- **Edit** takes the prompt back into the field (appended to what is there); **Remove** drops it.
- A queue whose agent ended or will not take a prompt (released, failed) is kept and never sent on its own: the echo
  area says so. Send now on such a row goes the way of any prompt to an ended agent (H2): back into the field while
  the agent's session is resumed, for Enter to send.
- The queue is kept with the session (H9): each change is saved to `sessions/<id>.continuity.json` (below) once the
  file was read. When a window opens the chat again, the kept queue goes in front of anything queued since, **paused**
  (`AdeChatActions.restore`): a queue never sends itself after a restart. The prompts Up recalls are kept there too
  (`AgentPromptAssist.recallKept`), at most 100.

### Context and usage

The composer follows the shown chat's transcript itself (`AdeComposer.follow`): its `Usage` and `ContextUse` events
fill a meter beside Send, the share of the context window in use, amber from 80 % and red from 95 %, with the tokens
and the session's cost in its tooltip. A cleared chat resets it; the transcript itself shows neither (see
[ade-transcript.md](ade-transcript.md)).

**What fills the context.** A click on the ring, or **Session: Show Context Usage** (`ade.contextUsage`, Session ▸
Agent and the palette), opens `AdeContextPopover` over it: the totals, a stacked bar across the window, and a row per
part with its tokens and its share. Escape, a click elsewhere, another chat or a cleared one closes it; the command
toggles it. The parts are those Claude Code's `/context` lists (system prompt, system tools, MCP tools, custom agents,
memory files, skills, messages, the autocompact buffer, free space); a deferred part (tools loaded only when asked for)
takes no room and is left out, and a part Editora does not know keeps the agent's own name.

- **Where the figures come from.** The Claude Code adapter asks the CLI with its `get_context_usage` control request
  (`ClaudeStream.contextUsageRequest`) when a chat starts (so a new chat shows its system prompt, tools and memory
  before the first prompt), after a rewind, and after every `result`. It sends the answer as a `usage_update` with
  `used`, `size` and the parts in `_meta.editora.context` (`ClaudeUpdates.contextUpdate`); `AcpJson.parseUsage` reads
  them into `Usage.parts`, and `TranscriptEvent.ContextUse` carries them. Before this the CLI's usage updates had no
  `size`, so a Claude Code chat's ring stayed empty, here and in the IDE's panel.
- **During a turn.** Each finished API message's usage update carries the window the CLI last gave
  (`ClaudeUpdates.contextSize`), so the ring moves as the turn goes. Those updates have no parts: the composer keeps the
  last parts and the popover says they are from the end of the last turn once the total moved by more than 1 % of the
  window.
- **A CLI that does not answer** (older than `get_context_usage`) leaves the meter as before: the request times out
  after `MCP_SECONDS` and its future is let go. Other ACP agents send only the totals, and the popover says so.
- The usage updates are kept with the chat's log like its other updates, so a chat opened again shows its last parts
  until its CLI answers anew.

![The context popover, light](images/ade-context/ade-context-light.png)
![The context popover, dark](images/ade-context/ade-context-dark.png)

`AdeContextPopoverShotsFxTest` writes these with `-Deditora.test.shots=<dir>`.

## Split view

**Session: Toggle Split View** (`ade.toggleSplit`) shows two chats side by side in the middle column (artboard 7 in
[ade-ui-design.md](ade-ui-design.md)). It has no default chord yet: the keymaps belong to the sidebar and keys work,
which gives it `Ctrl+Alt+\`, `⌘⌥\` and `C-M-\`.

- Each side is a `BorderPane` with its own `AdeTranscript` (so its own end box), its own `AdeComposer` and its own
  session header (`AdeChatSide.header`, in its `top` box); the header and its box swap with the focus like the rest.
  The header's change-set and way-back refreshes go to the side showing the chat (`headerOf`), a side's turn end
  refreshes its own header, and a catalog change refreshes both.
- One side is focused. Each side is an `AdeChatSide` (its region, composer, header, transcript and chat).
  `AdeSides` holds the focused one in `focused`, which every command reads, and the other in `parked`; focusing
  the other side swaps the two references (`AdeSides.focus`). So Send, Stop, Allow, the plan actions and the sidebar
  act on the focused side without knowing there are two. `onParked` runs a change on the other side (archiving the
  chat it shows, a closed IDE window, the restore) and swaps back. Never keep a side in a local across a focus
  change.
- A side takes the focus when anything in it takes the keyboard focus or is clicked (`AdeSplitView`). The sidebar's
  selection follows: it selects the focused side's chat, or nothing for an empty side, so a catalog change to the
  other side's chat never refills the focused one.
- The sidebar (a click, Enter, Next/Previous Chat) fills the focused side, and the side panes follow its chat. So
  do the PR banner and its watch (`AdePrWatch`): there is one banner, over the focused side's transcript, and it
  moves with the focus (`followFocused`). Archive on merge and Archive clear whichever side shows the chat (`letGo`
  through `unshow`). A Hand off that lands while its chat sits on the side the focus left shows the moved chat there
  (`moveChat` through `onParked`; merge rehearsal 2026-12-09, clash 12).
- Text that comes back to a chat later (a prompt a failed resume gives back, a plan comment its chat could not take,
  Fix checks' draft once the log arrives) goes to the composer of the side showing that chat (`composerOf`), not to
  the focused one: the focus may have moved meanwhile (merge rehearsal 2026-12-09, clash 14). So does a rewound
  prompt; for a chat no side shows, it becomes that chat's draft.
- A chat shows on one side only. Asking for the other side's chat moves the focus there and says so in the echo
  area (`ade.split.otherSide`).
- A sidebar row dragged onto a side shows there (see "The sidebar"). With the split closed, a drop on the left or
  right half opens it with the chat on that half; when that is the half the shown chat fills, the shown chat moves to
  the new side. With it open, the side dropped on shows the chat and takes the focus; the side that had it shows its
  previous chat again. **Session: Open Beside** (`ade.openBeside`; the row menu and the Session menu) is the keyboard
  way: the selected chat on the side the focus is not on, the split opened first when closed; it also opens (resumes)
  the chat, as Enter does.
- The focused side is marked by more than colour (ACC-05): the strip over it has a filled dot and bold text with a
  3 px accent edge; the other side's has a hollow dot. Each strip names the session its side shows ("No session open"
  for none), and the side's accessible text says which side and whether it is focused before the title
  (`ade.split.sideShows`; UI/UX review 2026-12-11, W8).
- The region cycle (`window.other`, ACC-06) visits the left side, its task list, the right side and its task list
  (`Content.centerRegions()`); moving to a side enters its transcript, past its header, and skips the task list
  pinned inside it. The card commands (Implement, Review, Retry…) act on the focused side's cards, so a focus move
  tells the menu to read their availability again. Hiding the side pane gives the focus back to the focused side
  (`Content.focusedCenter()`).
- Opening the split focuses a new, empty right side and moves the keyboard to the sidebar; the echo area says to pick
  a session (`ade.split.opened`) until one is picked, then clears (M6 smoke W5). Closing it keeps the focused side,
  unless that side is empty and the other shows a session: then the side with the session stays, selected in the
  sidebar, and the keyboard follows it if it was in the side that closed (UI/UX review 2026-12-11, V2).
- Each open side is at least `AdeWindowState.MIN_SPLIT_SIDE_WIDTH` (320 px, zoomed) wide, so its transcript, end box
  and composer's Send fit (M6 smoke S2: at the default 1280 px with a pane open each side was 249 px). The split view
  sets its own minimum width as it opens; `AdeController` hears it (`centerMinChanged`) and narrows the side pane,
  then the sidebar, down to their minimums (`dividers(…, centerMin)`). When even that leaves no room, it hides the
  side pane and says so (`ade.split.paneHidden`); its stripe button shows it again. Closing the split gives the
  columns back the widths they had.
- `ade-state.json` (schema 3) keeps `split`, `splitDivider` (0.15–0.85), `splitChats` (left and right record ids,
  `""` for an empty side; the same chat twice keeps the left) and `splitFocus`. With the split closed, `splitChats`'
  first id is the one chat shown, so it comes back too (Pauta WIN-08, M6 P7) unless a chat is shown by the time the
  catalog lists. The window gives the state to `Content.restoreState` as it is built; the chats are shown once the
  catalog lists them, and restoring starts no agent.

## Idle release

The plan's rule: one `AcpClient` per live session; idle sessions release their agent and resume from the log. The
IDE has no idle machinery for agents to reuse: its one chat per window runs until it is replaced. The language
servers' idle eviction (`SessionTable`) is per server and per window.

- A chat run here is releasable when its agent runs, no turn runs, no permission request waits and neither side shows
  it. After `AdeIdleAgents.IDLE_DELAY_NANOS` (10 minutes, a constant: the plan names no setting) of that, its agent is
  released: `AgentSession.dispose` ends the process, and the transcript and the record stay. The transcript gets a
  line saying so (`ade.session.released`). The record's status does not change: an idle chat stays IDLE or DONE, not
  FAILED.
- The delay counts from the last use: a turn beginning or ending (`busyChanged`), a permission request, and the chat
  being shown or leaving the screen (`AdeIdleAgents.seen`).
- A chat whose agent runs something with no prompt's turn is not releasable either: the Claude Code CLI agent says it
  with Editora's `_editora_background` update (`AcpJson.Background`: background commands from the CLI's
  `background_tasks_changed`, subagents left out, and whether the CLI runs a turn it started itself). Released, the CLI
  would take its background commands with it. While anything runs, the chat's row says WORKING, a prompt's turn that
  ends meanwhile included (`AdeChatLifecycle.rowStatus`); once nothing does, a row still WORKING says DONE, unread when
  not shown. The CLI's own turn shows as a turn running (`AgentSession.background`): Stop interrupts it, and its end
  ends what shows unless a prompt sent meanwhile is on its way. Learned from OpenCode 2.6.0 ("sessions with running
  background scripts shown as active, not idle").
- One `PauseTransition` is set for the next chat whose delay runs out, and set again whenever a chat is shown or
  hidden or a turn begins or ends. Nothing runs while no chat is releasable.
- The cap: at most `LIVE_EXTERNAL_CAP` (6) live external agents per ADE window. The in-process Editora Agent does not
  count. As an agent starts (`started`), the least recently used releasable external agents go until the count is
  back at the cap. A busy, waiting or shown chat is never released, so the count may pass the cap while they are.
  IDE windows' agents are theirs, and not counted.
- Opening a released chat resumes it with `AgentSession.resume(entry, keepShown, done)`. With `keepShown` the
  transcript stays unless the agent replays the chat (`session/load`): the clear then goes through the session's
  inbox, ahead of the replayed updates, and restarts the turn count (`TranscriptModel.restartTurns`), so the replayed
  prompts keep the turn numbers Rewind to here knows them by. A prompt sent to a released chat resumes it first and is sent once it is back.
  While it resumes, the composer's agent label says "resuming" (`ade.session.resumingAgent`) and so does the echo
  area; once it is back the echo area says so (`ade.session.resumed`, M6 smoke S16). A resume is no turn: a status the replay set to WORKING goes back to what the chat was.
- Selecting a released chat still starts nothing.
- A chat's own line in the window's echo area (its agent's status and errors, "Stopping the turn…") goes once neither
  side shows that chat, unless another line was said since (`AdeChatOwner.chatsShown`, `AdeWindow.Echo.unsay`; ADE
  re-check 2026-12-11, observation 1). Window lines stay.
- An agent that replays a `session/resume` it did not announce (no `loadSession` at `initialize`) would show the chat
  twice under the kept transcript, with its prompts numbered after the kept ones. The first replayed update of a
  resume that kept the transcript (`AgentSession.replaceKeptTranscript`) clears it and restarts the turn count, as a
  `session/load` does (ADE review 2026-12-10, L2). The Claude Code CLI's processes are tracked in `ProcessRegistry`
  as agents while they run (L5).

## Rewinding the conversation

Rewind to here (`AdeRewind`, docs/ade-transcript.md) puts files back. In a Claude Code session it can take the agent
back too (G6): the question is a choice (`AdeRewind.scopeQuestion`, `AdeChatActions.askScope`) of **Files and
Conversation** (the default) and **Files Only**; other agents keep the yes-or-no question and the note to the agent.

- **Message ids.** Each prompt goes with a uuid the ADE makes (`_meta.editora.messageId` on `session/prompt`, sent only
  to an agent that `steers()`); the CLI keeps the user message under it (`uuid` on the stream-json line) and echoes it
  (`--replay-user-messages`). `ClaudeCodeAgent` names each of the CLI's own top-level messages (assistant messages and
  tool results) to the ADE with an `_editora_message` update (`UpdateKind.MESSAGE_MARK`, `TranscriptEvent.MessageMark`).
  Marks are not transcript entries: the model keeps only the last one before each prompt (`resumePoints`), and the
  log writes one a turn (`{"type":"mark","id":…}`, the last before the next prompt or the turn's end;
  `AdeTranscriptLog.pendingMark`), so a long chat pays nothing for them. Prompts keep their uuid as `id` (and `during`)
  in the log, so a reopened chat still knows them.
- **The point.** `TranscriptModel.resumePoint(turn)` is the last mark before that turn's prompt; the chat's first prompt
  gives `CONVERSATION_START`; a prompt whose earlier turns left no mark (a log from before marks were kept) gives null,
  and the conversation is not rewound (the transcript says so and the note goes as with Files Only).
- **Done after the files.** Only when every file went back: then `AgentSession.rewindConversation` sends
  `_editora/session/rewind {resumeAt, prompt}`. The agent stops the CLI and starts it again with `--resume <session>
  --resume-session-at <resumeAt>` (the CLI keeps the chain up to and including that message; a later plain `--resume`
  follows the new leaf). A rewind to before the first prompt starts a new CLI session (`cliSession` in the agent's
  kept transcript), since the first prompt has no message before it. `--resume-drops-turn` is not used: it checks that
  exactly one turn is dropped, and a rewind may drop several. The transcript adds "The agent's conversation was rewound
  too", and no note goes with the next prompt. A failure falls back to the note.
- **A released session** keeps the rewind (`AgentSession.pendingRewind`) and passes it with the resume
  (`_meta.editora.rewind` on `session/load`): the agent's replay then leaves the rewound prompts out
  (`ClaudeTranscript.shown`), and its CLI resumes at the point.
- **Kept by the agent.** `claude-cli-chats/<id>.jsonl` keeps an `_editora_rewind` marker (and `_editora_fork` for a
  fork): until the next prompt is taken (its echo), every start of the chat's CLI resumes at the point, so a restart
  in between (an effort change, a crash, a relaunch) does not undo the rewind.

## Transcript log

Each chat this window runs writes what its transcript shows to `sessions/<id>.jsonl`
(`SessionCatalog.transcriptFile`; ADE review 2026-12-10, U17). `AdeChatLogs` holds one window's logs.

- **Writing.** `AdeTranscriptLog` is a view of the chat's `TranscriptModel`, made with the chat (`AdeChatLogs.track`).
  It keeps entries as they come, a reply's chunks joined and a call's updates merged, and hands them over as a
  `Batch` of entries: at once for the first of a burst, then at most every `FLUSH_MILLIS` (5 s), at a turn's
  end, and as the window closes (`flushAll`). On the catalog's write chain, off the FX thread, the batch's pictures
  are kept first (`TranscriptImageStore`, below), then its lines are made (`TranscriptLog.line`, redacted there) and
  appended to a file made `rw-------` on POSIX. A chat the catalog no longer has gets nothing: a delete removed its log, and a
  late write must not bring it back.
- **What is kept.** Prompts (with the uuid the agent keeps each under and whether it was sent during a turn), message
  marks (where a rewind of the conversation resumes), replies, thoughts, tool calls (title, kind, status, command, output, locations, diffs),
  tool lines, lines, failures, permission requests (their title), turn summaries and files, rewinds. Not the state:
  title, agent, model, mode, usage, plan. Every text goes through `SecretRedactor` first: the API keys of every AI
  provider in the settings, secret-named environment variables, well-known token formats.
- **Pictures** (ADE vs Claude Code Desktop gap G5; docs/ade-transcript.md, "Images"). A prompt's or a tool call's
  pictures are kept once each in `sessions/<id>.images/` (`SessionCatalog.imagesFolder`), the folder `rwx------`
  and each file `rw-------` on POSIX, named by the picture's SHA-256 and its type's extension: the same screenshot
  twice is one file. The line holds `"images": [{"file", "type", "name", "size", "w", "h"}]`, or `"kept": false`;
  never the bytes. Once kept, the picture is read from its file and let go from memory (`TranscriptImage.storedAt`).
  A session keeps at most `TranscriptImageStore.CAP` (200 MB): the files written or shown longest ago go first, and
  their entries show "not kept". A reader resolves only names that are a content hash's, inside the folder, so a
  line cannot point elsewhere. Deleting the chat deletes the folder (`SessionCatalog.deleteAll`). Pictures are not
  redacted.
- **Replays.** A clear starts a replay (a resume whose agent plays the chat again). What comes until the resume ends
  is written only when the log is empty, so a chat resumed after a relaunch is not written twice, and a chat from
  before the logs gets one from its agent's replay.
- **A closed chat** (no live session here) is read off the FX thread (`AdeChatLogs.load`, site `AdeChatLogs.read`)
  and shown read-only in a transcript of its own (`AdePastChat`, style class `ade-read-only`). Until it is read, and
  for good with no log, it shows the title card (`AdeEmptyStates.closed`). The last `KEPT_READ` (4) logs read are
  kept.
- **Opening it** fills the new chat's model from the log read, the writer muted (`AdeChatLogs.fill`), and resumes with
  `keepShown`. An agent that only reopens the chat keeps what the log showed; one that replays replaces it.
- **Search Sessions** (`ade.searchSessions`, Session menu) asks for words and searches every listed chat's log, archived
  ones included, off the FX thread: at most `HITS_PER_CHAT` (5) places per chat and `MAX_HITS` (200) in all, case
  ignored. A picker lists them with their chat and the words around them (`TranscriptLog.Hit`); choosing one shows the
  chat with the find bar open on the words (`AdeTranscript.find`, deferred until a closed chat's log is read).
- **Not here.** The sidebar filter does not search the logs (it filters titles), and the IDE's agent panel writes no
  log.

## Decisions

A session's Decisions (H9 of docs/ade-harness-wants.md; decision D6) survive the agent's compaction
(docs/ade-transcript.md, "Compacted"). `AdeDecisions` (app-wide, `SharedConfig.kept`) holds them per chat and hears
each chat's live transcript events (`AdeTranscriptLog.setOnLive`: not a log's fill, not an agent's replay):

- **Captured.** A question card answered (`AcpQuestions` answers: "question → answer"); a plan request answered or a
  turn's plan wait answered (approved or sent back, the plan's text or else the reply before it); a permission
  answered with an `allow_always` option (**Always allowed**, the request's title) or a `reject_*` one (**Refused**).
  Not an allow-once, not a declined question.
- **Pinned.** The pin button in a prompt's hover row, or **Pin to Decisions** in its right-click menu
  (`AdeTranscript.setOnPinPrompt` → `AdeSessions.pin`). Auto-fix's prompts have none. The same text twice is one.
- **Capped.** A decision is cut at 400 characters; the list keeps its newest within 2,000 characters
  (`SessionContinuity.MAX_CHARS`), the oldest going first.
- **Sent once.** A `Compacted` event marks the list pending; the next prompt sent (`AdeChatLifecycle`, as the rewind
  and run notes are) carries it as a note before the user's words, `<decisions>…</decisions>` in English, and the
  prompt's context line says "Decisions sent". Then it is not pending until the next compaction. An empty list sends
  nothing and clears the mark.
- **Shown.** The Plan pane's Decisions part (`AdeDecisionsView`) lists them with their kind; × removes one.
- **Kept.** `sessions/<id>.continuity.json` (`SessionCatalog.continuityFile`, `SessionContinuity`), version 1:
  `decisions`, `notePending`, `queue` (each prompt's text, context flag and attachments) and `recall`. Read and written
  on the catalog's write chain, off the FX thread, written only when it changed (atomically), deleted when empty and
  with the chat. A change made before the file was read is applied to what is read.
- **Not here.** An IDE-run chat (one shown in the IDE window) is not heard, so its answers are not captured there.

## Jump To… (Ctrl+K)

P10 of [ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md), idea 6 of
[ade-ux-comparison-round2-2026-12-12.md](ade-ux-comparison-round2-2026-12-12.md). **Jump To…** (`ade.jump`, View menu)
opens the window's Command Palette on more than its commands: the sessions, the projects, the commands and the words
of every session's transcript, ranked together in one list. It is the same `CommandPalette` (`showJump`), given a
`PaletteJump.Source` by the window (`Content.jumpSource()`, `AdeJump` over `AdeSessions`); the IDE window gives none,
so its palette is unchanged, and `palette.show` still opens the palette on the commands alone, with an empty query
(PAL-01, PAL-04, PAL-10).

- **Rows.** With no query: the sessions the window lists, the active ones newest first and then the archived ones
  (each says "Archived"), then the sidebar's projects and folders, then the commands in the registry's order. A
  session's row reads its title, then its project and branch muted; a project's, "New session in ~/src/editora". The
  kind leads each row as a quiet tag. Rows keep the palette's 36 px height; a long title is cut to 56 characters, a place's session title to 28.
- **Ranking** (`PaletteJump.rank`, off the FX thread like the palette's filter). Sessions, projects and commands are
  scored by `FuzzyMatch`; a command keeps the palette's score (`CommandPalette.scoreOf`). A session or project whose
  title holds the query whole gains what a command whose title is the query gains, so "login" puts "Fix the login form"
  first and "quit" puts Quit first. A match through a session's project or branch ranks below every title match. An
  archived session loses a little against an active one that matched as well. At equal scores a session comes
  before a project, a project before a command.
- **Transcript text.** From three characters on, every listed session's log is searched for the words, case
  ignored (`AdeTranscriptSearch`), on a thread of its own (`PaletteJump.Streamer`, threads named `jump-text`): the
  sessions and commands land at once, and each session's places are added under them as soon as its log is read,
  newest session first. A new query interrupts the search of the last, and nothing of it is listed after. A place reads
  its session's title and one line of the message, the words marked in the accent; the list says "Searching session
  transcripts…" while it is empty and the search runs. What is searched is what the transcript's find bar reads:
  prompts, replies, thoughts, tool calls' titles, lines and failures, never a tool's output. At most 3 places per
  session and 60 in all.
- **The shown session's folder** (T5 of docs/ade-ide-tools.md; D7: its worktree, else its project, never every
  project). Two sections, under the ranked rows and above the transcripts' places, each searched on a thread of its
  own and cancelled by the next character, as the transcripts are:
  - **Files** (tag "File", threads `jump-files`), from the first character: the walk the Files pane's filter uses
    (`ProjectWalk`, gitignored folders and dot-folders left out), `AdeJumpFolder.files`. It takes at most 2,000
    matching files, more than the Files pane's 500, because Jump lists only the best and a short query must not stop
    the walk before it reaches them. A file is taken when its name matches the query fuzzily or its path holds the
    query as typed (a fuzzy match through the folders alone would fill the cap with noise). The 50 best are listed,
    by the IDE's Go to File score (`FuzzyMatch.scoreOfPath`) and then the shorter name, each name with its matched
    letters marked and its folder muted after it.
  - **In the code** (tag "Code", threads `jump-code`), from three characters: the folder's files searched for the
    words, case ignored, by a `SearchService` the jump makes the first time and ends with the window, on Find in
    Files' backend: ripgrep while Settings → Search's "Use ripgrep when available" is on and its command launches
    (`Ripgrep.detect`, once per command, off the FX thread; `AdeJump.useRipgrep`), else the Java walker; gitignore
    applied either way. It runs on a channel of its own: the next query supersedes the
    last search there, and a query cut below three characters or the card closed cancels it
    (`SearchService.cancel`). At most 3 lines per file and 60 in all; a row reads "Shelf.java:42" and the line, its
    indent dropped and the words marked. `searchDetached` was not used: nothing can cancel a detached search.
  - The list says "Searching the session's files…" while it is empty and either runs. Nothing is walked or searched
    until Jump is open and a query typed; with no session shown, neither section is listed.
- **Choosing.** A file or a line of code opens in the Files pane's viewer (the pane is shown first through its own
  command when it is not on screen), at the line with the words selected (`AdeFilesPane.reveal(file, line, column,
  length)`); a file opens at its top. **Alt+Enter** (`CommandPalette.MENTION_CHORD`, named in the legend) adds the file
  or line to the shown session's composer as an `@` mention instead: a line is sent as the file at that line
  (`file:…#L42`, "src/Shelf.java:42"), a file as the file. Other rows ignore Alt+Enter. While the palette jumps, its
  query field claims `M-enter` (`KeyDispatcher.CLAIMED_KEYS`): else the window's dispatcher swallows an unbound plain-Alt
  chord (so it cannot open the native menu), and the IntelliJ keymaps would run Code Actions.
  A session is shown and its row selected; a project starts the New session flow in it
  (`newSessionIn`, the heading's +); a place shows its session with the find bar open on the piece of that message's
  line around the words (`AdeTranscriptSearch.phrase`), so the find lands on, scrolls to and marks that message rather
  than the first that holds the words. A closed session's log is read first, as Search Sessions does.
- **Sigils**, as Search Everywhere has them: `>` commands only, `#` sessions only, `@` projects only, `"` transcript
  text only (a closing quote is dropped), and `/` the shown session's folder: its Files and In the code sections alone
  (T5; `PaletteJump.FOLDER`, the one sigil that keeps two kinds, so `Scope` holds a set). `/src/main` searches for
  `src/main`, which a file's path in the folder matches. The legend names them.
- **Keys.** Ctrl+K (⌘K) in the CUA keymaps, where nothing else takes it; pressed again, it closes the card. Emacs
  keeps `C-k` for kill-line (the composer is a text field), IntelliJ keeps Ctrl+K for Commit, and VS Code and Sublime
  use Ctrl+K as a chord prefix; in those keymaps, and in all of them, the keymap's Search Everywhere key opens Jump
  To… in this window (`AdeController.KEY_ALIASES`; Ctrl+Shift+E, ⌘⇧E, Emacs `M-S-x`). The palette's own chord keeps
  opening the palette.
- **How fast** (`AdeTranscriptSearchProbeTest`, `-Dade.jump.probe=true`): 300 sessions with 50.6 MB of logs, warm
  page cache, the median of five runs on the 24-core Linux machine: a word no log holds (the whole scan) 179 ms; a
  word only tool output holds (every tool line parsed, nothing listed) 172 ms; a common word 2.1 ms, its first batch
  after 0.3 ms; an interrupt stops a scan within 0.1 ms; ranking 300 sessions and 600 commands 0.68 ms. No index is
  kept: a line is matched as written first (the query JSON-escaped, case ignored, no copy of the line), and only a
  line that holds the words is parsed.

## New session

**The start screen** (P5 of [ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md); drawn in
[ade-ui-design.md](ade-ui-design.md), "Start screen"). The middle column with no session open is a composer
(`AdeStartScreen`): "What should the agent do?", a large field, and a bar of chips under it: the **project** (the
window's project, the open IDE projects and recent session folders, then Other folder…), the **base branch**
("from main", shown while a worktree is on), the **worktree** toggle (New worktree / In the folder, shown for a folder
of a Git repository) and the **agent** (every agent, the ones not found on this computer marked). The **model** and
**mode** chips show once the agent offers any (`AdeAgentChoices.offer`). The chips' state is
`AdeNewSessionDialog.StartModel`: the dialog's folder check (`checkSoon`), the remembered worktree choice and base per
folder, and the branches read off the FX thread. Enter (Shift+Enter adds a line) or the round Send makes the same
`Request` the dialog's Start makes (`AdeNewSessionDialog.requestFor`, shared by both) and starts it through
`AdeSessions.start`, so the AI-off check, the trust prompt, the worktree cap and the errors are the dialog's; the
keyboard then lands in the new session's composer (V1). Send is disabled while the field is blank, while the folder is
gone (said under the card) and while AI is off.

**New Session** (`agent.newSession`, Ctrl+Shift+N in CUA, the sidebar's +, a heading's +, a recent project) shows the
start screen and puts the keyboard in its field, on the folder it was asked for. Over an open session it covers that
session's transcript, header and composer, with a link back to it; Esc or the link goes back and the keyboard returns
to the session's composer. The session stays open (and running) behind it, and a change of its record (a turn's end, a
title) leaves the screen where it is: the sidebar reports it as `AdeSessionList.Actions.changed`, not as a selection,
and going back shows the session as it is now. Each side of the split view has its own screen, so a draft survives a
rebuild.

Under the card: **Needs you** (the sessions waiting on you) and **Recent sessions** (the others, newest first), up to
five each, as cards with the title, project, state and age; a click opens the session. **Start from an issue…** (a
folder of a Git repository) opens the issue picker; see "Start from an issue" below. Pull requests and TODOs are not
offered yet.

**More options…** under the card, and **New Session with All Options…** (`ade.newSessionDialog`, no chord, in the
palette), open the dialog, carrying the draft, project and agent. The dialog asks for:

- a folder: the window's project, the open IDE projects and recent chat folders are offered, and Browse picks
  another;
- the agent;
- the model and the mode it starts in ("Mode and model", below);
- extra folders (G16, "More folders", below): grayed with the reason for an agent other than the Claude Code CLI;
- an optional first prompt.

It adds a catalog record, makes the chat, and sends the prompt if there is one; the keyboard then goes to the shown
side's composer, prompt or not, and for a worktree start once the worktree's callback shows the chat (UI/UX review
2026-12-11, V1: after a first prompt it stayed on the sidebar's New session button, so the next space opened the
dialog again and Enter started a second session in its own worktree). A blank folder makes a chat in a
private folder, as the IDE does. A typed path that is not a folder is named under the box, and Start waits until it
is a folder or blank. The window's project is read when the dialog opens, so a refocus on another project offers
that one first. In the first prompt, Enter or Ctrl+Enter starts the chat (when Start is enabled) and Shift+Enter
adds a line. With the worktree switch on, a line under the name and base fields says the name may be left empty (it comes
from the first prompt) and the base too (the branch checked out); the fields have no placeholders.

**The setup check** (T7 of `ade-ide-tools.md`, decision D8). New session's folder field and the
start screen's card each carry one line (`AdeSetupCheck.Line`, made by `AdeFirstRun.setupLine`) saying the first thing
a session in the chosen folder would lack, with Doctor's fix and **Open Doctor**. It runs the Doctor rows that folder
needs (`AdeSetupCheck.rows`, pure): the agent's program and its version (with AI on and an agent that is a program;
the Claude Code CLI also asked `claude auth status`), `gh` for a remote on GitHub or `glab` for one on GitLab (with
that support on) signed in with a token that works, a Chromium for Preview in a web project (TypeScript or Astro build
files, or an `index.html`), the language servers the root's build files call for (`DoctorNeeds`, LSP on, the server
not switched off) and a JDK for a Java build. The probes are Doctor's own (`DoctorService`'s pool, `DoctorProbes`,
`DoctorCoordinator.ghCheck`/`glabCheck`/`claudeCliRow`); the folder's root names and its remotes are read off the FX
thread first. A failure is a missing tool or a warning, except "could not say" (`claude auth status` that answered
nothing); a forge CLI whose `auth status` failed says its token may have expired. More than one failure: the first is
named and the line says Doctor lists the others. All well, or still checking: no line, and no gap.

The line never holds Start or Send. **Open Doctor** opens the IDE's Doctor tab through the Open-in-IDE path
(`WindowManager.inIdeOn` on the folder, then `MainController.showDoctor`); in the dialog it cancels the dialog first,
because the dialog is modal over the IDE's windows too (the start screen keeps what was typed). The check runs when
the dialog opens and when its folder or agent changes, and when the start screen shows a folder; one check runs at a
time (a second screen's waits), each folder's answer, per agent and per the settings that decide its rows, is kept
for the app's life, and Doctor's Refresh (any Doctor run, `DoctorService.refreshed`) makes the next one ask again. No
setting.

**No first prompt** (G18). Started with First prompt blank and no branch name typed, in a folder of a Git
repository, the session starts in its
project folder and where it runs stays a choice in its composer until a prompt is sent: the place chip
(`AdePlaceChip`, `AdeChat.runsIn`), set as the dialog left the worktree row. The first prompt makes the worktree then,
named from it (`AdeChatLifecycle.firstPromptPlaced`, the cap's question first when the project is at its cap), moves the
chat there (`moveChat`; no agent session yet, so any agent moves) and sends the prompt. See
[ade-worktrees.md](ade-worktrees.md), "Where a new session runs, in the composer". The dialog's line under the row says
the branch is named from the first prompt when it is sent.

### Start from an issue

Round-2 idea 10 (docs/ade-ux-comparison-round2-2026-12-12.md; Emdash, Kepler). **Start from an issue…** on the start
screen and **From issue…** under First prompt in the New session dialog (a folder of a Git repository, in a window that
can ask a forge) open `AdeIssuePicker`, over the window:

- **What it lists.** Nothing is asked before it opens. It asks `AdePrHost.where` which forge the folder's repository is
  on, then `AdePrHost.issues` for its open issues (`GitHubListQuery.open(100)`: `gh issue list`, or GitLab's
  `issues?state=opened`), newest first. The filter narrows them by number (`12`, `#12`), title or label. With none
  listed, Enter reads issue `#N` (a closed one too) or, for words, has the forge search its open issues (`--search`,
  GitLab's `search=`); a search's rows show as the forge found them (it matches descriptions too).
- **What it says instead of a list.** No forge, no remote, the client missing or signed out: `AdePr.problemText`, as the
  PR pane says it. The list call failed (no network): "Could not list the issues:" and the client's first line. None
  open: "No open issues on GitHub". A late answer to an earlier call is dropped.
- **The pick.** Enter, a double click or Enter in the list reads the issue with its text (`AdePrHost.issue`:
  `gh issue view N --json number,title,body,author,state,labels,url`, or GitLab's `issues/:iid`) and hands it on as a
  chip, and the picker closes. When the issue cannot be read, a listed one is attached with what its row knew and a
  line that its description could not be read; an issue typed by number is not attached, and the status line says why.

**The chip** (`AgentMention.Kind.ISSUE`, `AdeIssues.chip`) shows "#12 Fix the cart total", its address as the tooltip,
with ✎ (Edit issue text: a box with the text, Save keeps the edit) and ×. It carries `#12 title`, the address, the
labels and author, then the description cut at a line's end within 8,000 characters (`AdeIssues.MAX_BODY_CHARS`; the
chip says how many characters were left out and that the address has it all). One issue at a time: picking another
replaces it. An empty prompt gets "Work on issue #12.", selected so typing replaces it; what was typed stays.

**Third-party text.** The issue's text is the issue authors', not the user's. It is sent as an ACP resource at the
issue's address (`editora:issue/N` when it has none), its text a line that says it is issue #12's text as its authors
wrote it, context for the user's task and not the user's instructions, then the text between `<issue number="12">` and
`</issue>`, any `</issue>` inside defused (`AdeIssues.sent`). The prompt the user types stays the prompt; the
transcript's prompt card names the chip ("Attached: #12 Fix the cart total"), as it names a file, and the log keeps
that line, not the issue's text.

**The branch.** A session started with an issue gets a worktree (the switch is turned on; the user may turn it off),
its branch named from the issue rather than the prompt (`AdeIssues.branchTask`: `<prefix>12-fix-the-cart-total`, the
title's words as `AgentWorktrees.name` makes them; `issue-12` for a title with no ASCII word). It is not a name typed,
so a taken one becomes `-2`, `-3` as the worktree is made, never a refusal; a name typed in the dialog still wins. The
start screen's worktree chip and the dialog's hint say the name before Start. A session started with no first prompt
in the folder (G18) is named from the issue too when its first prompt carries it.

**The session.** It is titled after the issue's title, and its catalog record keeps the issue
(`SessionExtras.IssueLink`, the index's optional `issue` field, no schema bump: an older build dropping it only leaves
the `Closes` line out). **Open PR** ends the drafted description with `Closes #12` (both forges read it; never
translated), unless the description says so already; the user can edit it out in the question.

Tests: `AdeIssuesTest` (the chip's text and cap, the sent wrapper, branch names, the filter, Closes), `IssueViewParserTest`
(gh and GitLab answers, the calls), `SessionExtrasTest` (the `issue` field), `AdeIssuePickerFxTest` (a fake forge: no
forge, signed out, no network, none open, filter, `#N`, search, an unreadable issue, a late answer),
`AdeNewSessionBranchFxTest` (From issue… attaches and names the branch, `-2` when taken), `AdeStartScreenFxTest` (the
picker, the chip, Enter: branch `-2`, title, the record's issue, the prompt card).

## Mode and model

The composer carries the chat's **model** and **mode** (the permission mode: Ask, Edit, Plan, Auto for Claude Code;
whatever an ACP agent advertises) as two chips on the composer card's bar (`AdeChoiceChip`, worked out by `AdeAgentChoices`). Each
lists the agent's own choices, `AgentSession.models()` / `modes()`, with the one in force ticked; a pick calls
`setModel` / `setMode`. Nothing is hard-coded but the Claude Code CLI's four modes, offered before it ever ran.

A third chip, **effort**, shows when a live agent offers a reasoning level: an ACP config option of category
`thought_level` (`AcpJson.EFFORT_CATEGORY`, `AgentSession.efforts()` / `setEffort`). It is hidden otherwise. A mode,
model or level the agent reports but does not list is named as "the agent's", never as its raw id (U13), and a menu
row carries the option's description when the agent gives one.

The Claude Code CLI offers one (G10 of [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md)): `ClaudeCodeAgent`'s
`effort` option lists **Default** (no `--effort`: the CLI's own level for the model), then the levels the current
model lists as `supportedEffortLevels` in the CLI's `initialize` answer, ordered as `ClaudeCli.EFFORTS` (`low`,
`medium`, `high`, `xhigh`, `max`, what `claude --help` gives for `--effort` in 2.1.332). A model the CLI did not list
gets the levels any listed model has; a CLI that lists none (older ones) gets no option, so no chip. A pick switches a
running CLI at once (`apply_flag_settings` with `effortLevel`; `null` for Default), and every start passes
`--effort`. The level is not a start choice in the session record (U13 kept it so); the agent keeps it instead, as an
`_editora_effort` line in the chat's `claude-cli-chats/<id>.jsonl` (`ClaudeTranscript.EFFORT_UPDATE`, never replayed),
and a resumed chat starts in the last one.

- **Live.** A chip follows the transcript's `ModelLabel` / `ModeLabel` events, so it moves with a pick, with the
  agent's own switch (`current_mode_update`; Implement leaving Plan; the Claude Code CLI falling back from Auto, which
  arrives as a `config_option_update`) and with a session that opens or ends. Each side of the split view has its own
  composer, so each shows its own chat's.
- **Disabled, with the reason.** An agent that runs and offers no modes (or models) says so; so does a chat whose agent
  has not run and of whose agent nothing is known yet. The reason is the chip's tooltip and accessible help (on its
  holder, since a disabled control takes no hover); `agent.selectMode` and `ade.cycleMode` say it in the echo area.
- **An agent that does not run** (released while idle, ended, not started yet): the chip offers what that agent last
  offered in the ADE (`Settings.adeKnownModes` / `adeKnownModels`, kept as each session opens), after **Agent
  default**. A pick becomes the chat's start choice and applies as the agent starts, before the prompt that woke it
  goes; the tooltip and the echo area say so. This is simpler than disabling the chip: the same start choice already
  carries the New session dialog's pick and a relaunch's. A chat an IDE window runs cannot keep a pick for later, so
  its chip is disabled while that window's agent is not running.
- **A chat shown read-only from its log** (not opened, so no `AdeChat`): the chips show its record's model and mode
  among what its agent last offered (`AdeAgentChoices.state(Kind, SessionRecord)`); a pick goes into the record, which
  Open, or a prompt, resumes it with. The effort chip is hidden. Before, the preview set no chips, so the first chat a
  window showed had none and a later one kept the last opened chat's.
- **Auto and bypass** (`AdeAgentChoices.risky`: `auto`, `bypassPermissions`, `yolo`, `full-access`) skip approval
  prompts. Their chip is amber and starts with ⚠, and their menu row says "no approval prompts", so it does not rest
  on colour (ACC-05). Edit (`acceptEdits`) still asks before commands, and Claude Code's `dontAsk` refuses what was
  not allowed beforehand; neither is marked.

**Start choices.** `AgentSession.startWith(model, mode)` names what the agent is put in each time it starts. Right
after `session/new` (or a resume) is adopted, `applyStartChoices` sends `session/set_model` then `session/set_mode`
(or the matching `session/set_config_option`) and only then completes, so the first prompt reaches an agent already
in them: an Auto session's first turn does not stop to ask. A model or mode the agent does not offer is left as its
default, and the status line says so ("Claude Code does not offer the mode “x”: the session starts in its default
mode"). The IDE's panel never sets start choices, so its chats start as before.

**Kept.** Every change (`Place.choicesChanged`: a pick, the agent's switch, the start choices applied or dropped) is
written to the chat's `SessionRecord` (`model`, `mode`, fields the catalog already had) and becomes its start choice.
A chat opened again after a relaunch, an idle release or a hand off is made with its record's model and mode, so its
agent is put back in them as it resumes.

**New session** has **Model** and **Mode** rows: the agent's default first, then what that agent last offered, each set
as the agent's last new session started (`Settings.adeStartModels` / `adeStartModes`, per agent id). Changing the
agent refills them. The rows are always there, so the dialog's height only changes with the worktree rows (N2) and
with the line under them (`Form.choicesHint`) that says, while the agent has offered neither models nor modes, that
they come once it has started a session (Windows smoke 2026-12-11, L4). A mode the agent refuses (an error to
`session/set_mode`, as a pick or as the start choice) is said as "Claude Code kept the mode “Ask”: …"
(`status.agent.modeKept`), not as a failure; the chat's start mode follows the mode in force, and the dialog forgets
the refused mode if it was the agent's remembered one (`AgentSession.Place.modeRefused` →
`AdeChatLifecycle.forgetStartMode`). The Claude Code CLI refuses by moving the mode back with an update instead (#2281):
that path changes the chips and says nothing.

**Keys.** `agent.selectMode` and `agent.selectModel`, the IDE's commands, open the IDE's picker (a QuickOpen over the
same choices, the current one marked) on the focused chat. `ade.cycleMode` moves it to its next mode, wrapping, as
Shift+Tab does in Claude Code; Shift+Tab itself stays focus traversal (ACC-06). Choose Mode is `Ctrl+Alt+.` (`⌘⌥.`)
and Next Mode `Ctrl+Alt+Shift+M` (`⌘⌥⇧M`), the same in every keymap and free in all nine; Choose Model has no chord.
The three are the Session menu's **Agent** submenu, and the two with chords are in the Ctrl+/ list.

## Outward actions

H5 of the ADE harness plan (`docs/ade-harness-wants.md`, PR #2416), decision D4. A command whose effect leaves the machine and others
see asks first, in every mode, Auto and bypass included. `AgentOutward` (`com.editora.agent`, pure) sorts a shell
command line into classes: **pushes** (`OWN_PUSH`, the session's own branch; `PUSH`, anything else: another branch,
a tag, a forced or deleting push, `--all`, a URL or path, a push after `cd` or through `xargs`), **forge** changes
(`gh` and `glab` pull or merge requests, issues, releases, repositories, gists, workflow runs, secrets, `api` calls
that write), **publish** (`npm`/`pnpm`/`yarn`/`bun publish`, `mvn deploy`, Gradle `publish*` but `publishToMavenLocal`,
`cargo publish`, `twine upload`, `poetry`/`uv`/`hatch publish`, `gem push`, `docker push`, `goreleaser`, …),
**deploy** (`vercel`, `netlify deploy`, `fly deploy`, `kubectl apply` and other writes, `helm upgrade`, `terraform
apply`, `pulumi up`, `firebase deploy`, `wrangler deploy`, `aws s3 sync`, `gcloud … deploy`, …) and **mail** (`git
send-email`, `sendmail`, `mail -s`, `curl --mail-rcpt`). It splits the line where the shell would (`&&`, `||`, `;`,
pipes, `&`, subshells, `$(…)` and back-ticks, also inside double quotes, `sh -c '…'`, `eval`) and skips `VAR=x`,
`env`, `sudo`, `nice`, `timeout`, `npx` and the like. A `--dry-run`, `--help` or `--version` is not outward. It reads
the line, not what it runs: a script, an alias or a program it does not know goes unseen. It is a gate on the common
case, not a sandbox (D8 plans that).

**Allowed by default:** the session's own push: a push to a remote named by name (or none) of `HEAD` or the
session's branch, to a branch of the same name. The branch is the worktree's (`SessionRecord.branch` when the chat has
a `worktreeFolder`; `AdeChatOwner.ownBranch`); a chat in the project folder has none, so every push of it asks.
**Every other class asks**, unless the project allows it: the outward card's **Allow… → Always allow ‹class› in this
project** keeps the rule `outward:<class>` among the project's "Always allow" rules (`Settings.agentAllowRules`, no
schema change), which **Settings → AI Agent → Always-allowed requests** lists ("outward actions: pushes to other
branches") and removes.

**Where it hooks in.** `AdeChatPlace.outwardGate()` gives each ADE chat an `AgentOutward.Gate` (its own branch); the
IDE's panel gives none and is not gated. `AgentSession` reads it on the FX thread as the agent starts and, once the
session is adopted (before the first prompt), registers it by agent session id (`AgentOutward.watch`), and drops it
when the session ends. Then:

- **Claude Code CLI.** `ClaudeStream.initialize` registers a second PreToolUse hook, `editora_outward`, on `Bash`
  (with `timeout` a day and `onFailure: block`, so a card left open or a failed callback never lets the command
  through). PreToolUse hooks run in every permission mode. `ClaudeCodeAgent.outward` answers it: for a watched chat
  and an outward command outside the default, it asks `session/request_permission` (this once, or reject) and answers
  the hook `allow` (the CLI's own check is skipped: one card, not two) or `deny` with what the model is told. Anything
  else continues to the CLI's own check. Auto-fix's deny rules (`AgentGuards`) still refuse first.
- **Editora Agent.** `run_shell` asks through `Tool.Context.allowOutward`: every time, in every mode but Plan, with no
  "Allow for this chat".
- **Other ACP agents.** They run their own commands. Where they ask (`session/request_permission` with an `execute`
  tool call and its command), `AgentOutwardCards.check` turns the request into the outward card: no kept rule answers
  it, the agent's own standing allow (`allow_always`) is left off, and its title starts with ↗ ("↗ Outward action:
  pushes to other branches"), which the decision dock shows on its muted line. Where they do not ask (a mode that
  asks nothing), `AgentOutwardCards.observe` flags the turn once the call has ended: a line "↗ Outward action ran
  without asking (‹class›): ‹command›". A request whose every outward part is of a class the project allows is
  answered unasked.

Cost: one pass over the command's words per shell command or permission request; no hot path is touched.
`AgentOutwardTest` (pure: each class, chained commands, `git push origin HEAD:main`, the own push),
`ClaudeCodeAgentTest` (the CLI's hook in Auto mode: card, deny, allow, unwatched), `RunToolsTest` and
`AdeOutwardCardFxTest` (the card over a kept rule, Reject, Always allow, answered unasked after, the unasked flag).

## First launch

A launch that opens only the ADE never shows the IDE's Welcome page, which asks once which keymap to use. Until a
keymap is chosen (`keymapChosen`), the ADE's start screen asks the same question: one button per keymap and a link
that keeps the active one. The answer is the app's keymap, in every window, and the question does not come back.
Vim mode is the editor's, so only the Welcome page offers it.

**The first-run screen** (G18; [ade-ui-design.md](ade-ui-design.md), the Empty artboard). While the catalog, once
listed, holds no session at all (archived ones count), the start screen lists the IDE's recent projects under its
card (`AdeRecentProjects`): up to eight, ordered as the Welcome page orders them (`WelcomeText.recentProjects`: by
the projects' most recently opened files, then the rest), a project whose folder is gone left out, each a button with
its digit, its name, and its folder (home as `~`) and branch; then **Other folder…** (a folder chooser). Picking one
chooses it on the start screen with the keys in its field (`AdeSessions.newSessionAt`), as a project heading's **+** does;
a folder that is no project is offered as a plain folder. The folders are checked and the branches read
(`git symbolic-ref`, only for a folder in a Git repository) off the FX thread, once per showing. Tab reaches every row;
while the keys are in the list, the digits 1–9 typed with no modifier press the numbered rows (WELC-08); each row's
accessible text names its project, folder and branch. The rest stays as it was: the AI-is-off card while AI is off
(ADE full review, U1; Send waits for it), the agents found, the keymap question. The list comes when the
first listing finds the catalog empty and goes once a session exists (`AdeSessions.listed`). The empty state does not
take the focus, so a key typed in the sidebar's filter or elsewhere is never taken by the list. The start screen
shown over a session lists no recent projects.

## A chat with no IDE window

`AdeChatPlace` gives an `AgentSession` what a window would, without one:

- Settings, the echo area, dialogs and the trust prompt come from the ADE window.
- The project root is the chat's folder.
- A file the agent touches that is open in an IDE window is that window's buffer (`WindowManager.bufferAnywhere`).
  An unmodified tab is reloaded after the write. A closed file is read and written on disk.
- Before the agent writes a closed file, `AdeHistoryRecorder` copies the old text into Local History and saves it
  to disk. Then the write goes ahead. This is the same durable rule as the IDE's (`HistoryCoordinator`): fold,
  prune, the project budget, and no copy of an encrypted file. IDE windows refresh their history views.
- `.editorconfig` charsets apply when EditorConfig support is on.

With M2 ([ade-m2-project-services.md](ade-m2-project-services.md), step 6), the Editora Agent in a chat's folder
reaches the folder through its project services. It can use language tools, Git, search, Local History, reviews and
test runs; a file an IDE window shows still goes to that window. The chat holds the folder's services while its agent
runs. The window-only tools (`propose_edit`, `show_file`, debugging, Spring) are not offered. A chat in a private
folder has none of this.

Still missing: attachments and the chat's prompt history. Worktree and model choices in New session wait for M5.

### Editora's tools

Every other agent (Claude Code, the Claude Code CLI, Gemini, Codex, …) is offered Editora's MCP server, `editora`, as
an IDE window's agent is: `AdeChatPlace`'s `Ops.editoraTools()` answers it at `session/new` and at every
`session/resume`, while `Settings.agentEditoraTools` is on, whatever the MCP setting (docs/ade-harness-wants.md, H1,
2026-12-13; before that the MCP setting had to be on too). The Editora Agent is offered none: its tools are in-process,
so it would have them twice.

- **For the chats alone.** With the MCP setting off, the server still runs for the ADE's chats, but
  `McpServer.chatsOnly` (read on every request: `!mcpSupport`) refuses any request that carries no live chat token
  (`McpChats`, in the relay's environment), `/hook` included. The endpoint file's bearer token alone, which any of the
  user's own clients would send, gets 401. Turning MCP on opens it to every client with no restart.
- **Pinned to the chat's folder.** A chat's token is registered with its folder (`McpChats.register(id, sessions,
  folder)`), and `McpServer.rootFor` answers its requests about that folder whatever `Editora-Root` they send, so an
  agent that calls the server directly with its token cannot reach another folder. Chats run only in trusted folders
  or private ones Editora made (`AdeChatLifecycle`'s trust checks).
- MCP turned off in an IDE window while a chat holds a token keeps the window's server for the chats
  (`WindowMcpSupport.keepForAde` → `rebind(appRouter)`, `mcpOwner` null); it stops only once
  `agentEditoraTools` is off too (`stopUnowned`).

- The server is the app's one `McpServer` (`MainController.mcpServer`). With only the ADE open it still runs:
  - the last IDE window to close hands it, port, token and endpoint file unchanged, to the ADE
    (`WindowMcpSupport.stopMcpIfOwner` → `rebind(appRouter)`, `mcpOwner` null);
  - a launch that opened only the ADE starts it for the first chat that needs it (`AdeChatOwner.editoraMcp` →
    `WindowMcpSupport.ensureForAde`), and loads no ADE class on an IDE-only start;
  - an IDE window that opens later takes it over (`applyMcpSupport` adopts an unowned server);
  - the chats' tools turned off with MCP off, the ADE closing or the app quitting stops an unowned server
    (`WindowMcpSupport.stopUnowned`).
- Its tools go through `McpWindowRouter.AppWindows`: a file an IDE window shows goes to that window, any other file to
  the deepest live folder's windowless bridge (an ADE chat holds its folder's lease while it is offered the tools).
- Proposals show in the session (2026-12-13). A proposal used to be a tab in an IDE window. An ADE chat's
  `propose_edit` went to the IDE window holding the file and opened out of sight; nine in a row timed out after 4
  minutes each. Now a chat whose token has its window's tools gets a card in its own transcript, in the decision dock
  (`McpTools.chatProposal` → `McpChats.Sessions.reviewEdit` → `AdeSessionTools.reviewEdit`):
  - The card asks "Allow this change?". Its title is "Proposed change to User.java", with the agent's reason when it
    gave one. It shows the diff and the file as a link, and offers **Accept** and **Reject**. No mode answers it
    unasked, as with a site card. A reason for a Reject goes from the composer as a prompt after the turn
    (P3).
  - The text is read where the chat's edits go: the IDE window that shows the file, else the session's folder on
    disk. An accepted change is applied there as one edit (`replaceBuffer`), unless the text changed while the card
    was up. The agent then reads `CHANGED_MEANWHILE` and nothing is written.
  - `edit_buffer` asks on the same card while every agent edit needs approval, unless the chat's mode edits without
    asking (Edit, Auto, bypass and the like: `McpChats.editsUnasked`, from `McpChats.Sessions.mode`). The chat's mode
    decides for its Editora edits as for its agent's own file tools (2026-12-14: a Claude Code chat on Auto got a card
    for each `edit_buffer`). Clients outside the ADE keep the setting.
  - The agent's own permission card is skipped for a call Editora asks about itself (`McpChats.asksItself`:
    `propose_edit`, and `edit_buffer` while the card above asks), so the user is asked once, on the diff card
    (`ClaudeCodeAgent.Config.editoraAsks`; 2026-12-15: an Ask chat got the CLI's card, then the diff card). Since
    2027-01-01 so it is for `rename_symbol`, `apply_code_action` and `format_buffer`. Their `dry_run` keeps the agent's
    card, as Editora shows none for it. In a mode that edits without asking, a change that moves files can still get
    both: that it moves files is known only once the language server has planned it, after the agent's card.
  - The card waits up to 30 minutes, as a start card does, and so does the chat's relay for these calls
    (`McpStdio.timeout(…, chat)`). A cancel withdraws it.
  - A chat with no ADE window to ask in is not offered `propose_edit`, and a call is refused at once
    (`McpTools.NO_PROPOSALS_IN_ADE`).
  - Every other client still gets the IDE window's tab.

  Guarded by `McpAdeChatProposalTest`, `AdeSessionToolsTest` and, end to end through the relay,
  `AdeProposalCardFxTest`.
- The relay is `editora mcp --root <the chat's folder>` (`AgentOpsHost.editoraServer`). The relay sends the folder in
  the `Editora-Root` header, and the server answers the calls that name no file (`find_in_files`, `git_status`,
  `todo_scan`, `get_diagnostics` without a path, …) about it (`McpBridge.scopedTo`, `McpWindowRouter.Scoped`): the
  IDE window on it, else its windowless bridge. A chat in a private folder has no `--root`. The IDE panel's relay
  names its window's folder too.
- An ADE chat's relay also holds the chat's token, in its environment (`McpChats`, sent as the `Editora-Chat-Token`
  header): the server then offers the chat's browser tools, on its own tab
  ([ade-browser.md](ade-browser.md#as-built-b3)), and its side-session tools. Other clients are offered none.
- One relay per live chat: it is the agent's child, so idle release and the end of a chat end it (an external agent's
  process tree is killed, the Claude Code CLI's descendants destroyed, and `editora mcp` ends with its stdin). A relay
  is a JVM of its own: about 120 MB resident on Linux with the app's heap options (2026-12-10), as the IDE panel's
  relay already was. The ADE adds one per live chat, at most `LIVE_EXTERNAL_CAP` (6) per window.
- With only the ADE open, its palette has the switches (`AdeSwitches`, adl's answer to observation 3 of the
  2026-12-11 re-check), under the IDE's own ids: `agent.toggleEditoraTools` (the chats' tools, with no notice since
  H1: with MCP off they are open to the chats alone), `agent.togglePreferEditoraTools`, and
  `theme.setAppTheme`, `theme.setEditorTheme` and `theme.reloadUserThemes`. Each is saved and applied in every window
  (`WindowManager.toggleAgentEditoraToolsFromAde` and its neighbours). The tools and the preference are read as a chat's agent
  starts (`session/new`, `session/resume`, the CLI's spawn), so the status line says a running chat follows when its
  agent starts again; the chats' tools turned off with MCP off stop a server no window owns at once. The empty
  state's "AI is off" card has a line about the tools (`AdeFirstRun.card(offerTools, …)`), ticked as
  `agentEditoraTools` is (on by default, H1): an opt-out, saved as Turn on AI runs
  (`WindowManager.setAgentEditoraToolsFromAde`), with no notice. The New session dialog's copy of the card has no such
  line and leaves the setting as it is.
- The Claude Code CLI is asked to prefer them (`agentPreferEditoraTools`, on): while the `editora` server is offered,
  `ClaudeCodeAgent` writes `ClaudeCli.EDITORA_TOOLS_PROMPT` to an owner-only temp file and passes it with
  `--append-system-prompt-file`. It is a preference, not a ban: diagnostics after an edit, language-server navigation
  rather than grep, `test_results`, `local_history`, `open_file`. There is no run-configuration MCP tool to name.
  External ACP agents are not asked: ACP's `session/new` has no system-prompt field.

## One chat in both windows

When an IDE window runs a chat live, the ADE shows it from that window's `AgentCoordinator`. The same
`TranscriptModel` drives both views, and a prompt typed in the ADE goes through `coordinator.sendPrompt`. There is
one agent process, not two. The match is by ACP session id (`WindowManager.liveIdeChat`).

The other way round, an IDE window never resumes a chat that runs live somewhere else. Before
`AgentCoordinator.resumeSession` starts an agent (from the Chats list, the resume picker or `--resume`), it asks
`WindowManager.showLiveChatElsewhere(acpId, window)`:
- another IDE window whose panel runs that session live comes to the front;
- else the ADE window, through `AdeWindows.showLiveChat`, comes forward showing that chat
  (`AdeChatLifecycle.showLive`, only a chat run by the ADE's own `AgentSession`).

The IDE then says where the chat runs (`status.agent.runsElsewhere`) and starts nothing. A second agent on one
session would write its log twice and show two different transcripts (ADE review 2026-12, O1).

"Runs" includes "is starting": `AgentSession.runsOrStarts(acpId)` is true from the moment a resume of that session
begins (spawn, initialize, load), not only once `isLive()` is. Both directions use it, so Open in the ADE and a resume
in an IDE window within one start do not both start an agent. And when the ADE's own agent for a chat is gone (a
failed or declined resume, an agent that ended, an idle release) while an IDE window runs that chat, `current()`
drops the dead session and shows the chat from that window, so Open never resumes it a second time (ADE review 2026-12
round 2, A2).

"Already shown" is the `Chat` object, not its id (`shownChat`). A chat shown from an IDE window and then made here,
after that window moved on, keeps its id; the transcript view, the busy follower and the plan host move to the chat's
own model (round 2, A1).
`AdeWindows` keeps every `com.editora.ade` type, so with no ADE window opened nothing of the ADE loads.

## Closing and archiving

- Archive ends the chat's agent and hides the chat. The echo area offers **Undo**. Archiving a chat whose turn runs
  asks first (**Archive and stop**, `mayStopTurnOf`; ADE full review 2026-12-10, L6).
- A chat an IDE window's AI Agent panel runs is neither archived nor deleted from the ADE: the ADE does not own
  that agent. The echo area says to start a new chat in that window first.
- When an IDE window closes, the ADE lets go of the chats it showed from that window at once, and the Terminal pane
  ends the shell of a folder only those chats worked in (round 2, K6).
- Delete (`ade.deleteSession`) asks first and removes the record. The agent's own session files stay.
- Delete… in an IDE window's Chats list refuses a chat the ADE (or another window) runs and shows it there
  (`AgentCoordinator.runsElsewhere`). A chat whose record goes from the catalog while the ADE holds it (deleted
  elsewhere) is let go: its agent stops (`letGoVanished`; ADE full review 2026-12-10, L1). A chat started in the ADE
  stays in its records until a listing has it (`AdeSessionRecords.added`), so a listing written before the chat's
  add, heard after the chat started, does not let it go mid-turn.
- Closing the ADE with turns running asks first. Quit asks one question, "Quit Editora?", which says how many agents
  are working (IDE windows' and the ADE's, `WindowManager.workingAgents`) and which terminals run a program; with an
  IDE window open it is the IDE's own quit question, and with only the ADE open it is asked only when something runs
  (`AdeWindows.mayQuit`; ADE full review 2026-12-10, L7).
- Closing runs every step even when one throws (`CloseSteps` in `AdeSessions.dispose`, `AdeChatLifecycle.stopChats` and
  `AdePanes.dispose`,
  try/finally in `AdeController`): the agents and terminals stop and the window manager hears the window closed
  (round 2, K4). A worktree made or restored after the window closed starts no chat (L4); the worktree is left and
  named in the log.
- `AdeChatLifecycle` holds the window's one `disposed` flag, set first as it closes. A call that comes after that (a
  New session dialog answered late, a Retry, a plan card's action or a queued prompt, an archive, a delete, a hand
  off or a way back that lets its chat go) does nothing: no prompt reaches an agent, an IDE window's included, the
  catalog is not written, nothing is asked, and no IDE window's chat is taken on (ADE full review 2026-12-10, L11).
  Stop and `showLive` need no check: the close empties the window's chats, and nothing puts one back.
- The catalog's load turns a chat stored as Working or Needs you into Idle: no agent runs before it is read (round 2,
  S2). A failed write is said once in the echo area (`SessionCatalog.watchSaveFailures`), and a failed open is tried
  again by the next New session (L8).
- Programs running in the Terminal pane are asked about, as the IDE asks about its own terminals, when Settings asks
  before ending a busy terminal (`terminal.confirmClose`): closing the window (`mayClose`); Quit, whose question lists
  them with the IDE windows' (`WindowManager.busyTerminals`), as does the ADE-only Quit (`AdeWindows.mayQuit`); and
  archiving or deleting the last chat in a folder, whose terminal goes with it (`mayEndTerminalsOf`). Terminals of a
  folder another chat works in, or that the pane shows for another chat, stay and are not asked about (ADE review
  2026-12 round 2, K1). Archive on merge asks too; a No keeps the chat for the window's life.
- Archive on merge (`AdeSessionPr.archiveOnMerge`) follows `adeArchiveOnMerge` (on by default, as it always was; G14).
  Off, a merged pull request leaves the session where it is and the echo area says once that it merged.

## Commands and keys

The Session menu keeps the session list's rows (New Side Session among them), navigation, the split view and Stop at
its top level, 20 rows at most. Four submenus hold the rest (M6 smoke S13; it was 30 rows): **Branch** (Review, Commit, Merge,
Cherry-pick, Push, both Hand offs, Open in IDE), **Pull Request** (Open PR, Fix checks, Refresh), **Plan and Turn**
(the transcript cards' commands, Rewind to Here, which moved there for New Side Session, and Find in Transcript) and
**Agent** (Choose Mode, Next Mode, Choose Model, then Tools and MCP Servers, Add Folder and Remove Folder; it was
**Mode and Model** until G16 and G17 added the last three). `AdeSessions.menuRows()` places them and `menuSubmenus()` lists their rows.

| Command | Default keys |
| --- | --- |
| `agent.newSession` | The IDE's New Session chord (Ctrl+Shift+N in CUA): the start screen |
| `ade.newSessionDialog` | None; the start screen's More options… |
| `agent.focusChat`, `agent.previousChat`, `agent.nextChat`, `agent.stop` | The IDE's chords |
| `agent.toggleChats` | Toggles the sidebar |
| `ade.openSession`, `ade.renameSession` | Enter, F2 in the list |
| `ade.nextWaiting` | Ctrl+Alt+W (⌘⌥W, Emacs `C-M-w`) |
| `ade.goToSession1` … `9` | Ctrl+1 … 9 (⌘1 … 9; IntelliJ on macOS ⌃1 … 9, its ⌘ digits being tool windows) |
| `tool.adeDiff` … `tool.adeHistory` | Ctrl+Alt+1 … 9 (⌘⌥1 … 9, Emacs `C-M-1` … `9`) |
| `agent.permission.allow`, `.allowAlways`, `.reject` | Ctrl+Alt+Y, Ctrl+Alt+Shift+Y, Ctrl+Alt+X (the IDE's too) |
| `ade.toggleUnread`, `ade.togglePin`, `ade.archiveSession` | Ctrl+Alt+U, Ctrl+Alt+Shift+P, Ctrl+Alt+Shift+A |
| `help.keyboardShortcuts` | The keymap's Toggle Comment key (Ctrl+/, ⌘/, Emacs `M-;`); no `C-h b`, since the pickers keep `C-h` for their docs key |
| `ade.toggleSplit` | `Ctrl+Alt+\` (`⌘⌥\`, Emacs `C-M-\`) |
| `ade.newSessionHere`, `ade.openGroupInIde`, `ade.toggleGroup`, `ade.addAsProject` | None; the sidebar heading's menu and keys |
| `ade.newProject` | None; File ▸ New Project…, the start screen's project chip and the first run's list ([ade-projects.md](ade-projects.md#new-project)) |
| `agent.selectMode` | `Ctrl+Alt+.` (`⌘⌥.`, Emacs `C-M-.`), in the IDE too |
| `ade.cycleMode` | `Ctrl+Alt+Shift+M` (`⌘⌥⇧M`, Emacs `C-M-S-m`) |
| `agent.selectModel` | None |
| `ade.plan.implement`, `ade.plan.reject` | `Ctrl+Alt+Shift+I`, `Ctrl+Alt+Shift+X` (`⌘⌥⇧I`, `⌘⌥⇧X`; Emacs `C-M-S-i`, `C-M-S-x`) in all nine keymaps (C20) |
| `ade.transcript.find`, `ade.searchSessions` | The keymap's Find and Find in Files keys (`find.show`, `search.inFiles`), from anywhere in the window (W6) |
| `ade.jump` | Ctrl+K (⌘K) in the CUA keymaps; in every keymap, its Search Everywhere key (`search.everywhere`) from anywhere in the window (P10) |

`AdeController.KEY_ALIASES` runs a window command on an IDE command's key from anywhere in the window, the composer
included, through the dispatcher's first look (`KeyDispatcher.setPreDispatch`): Toggle Comment lists the keys, Find
finds in the transcript, Find in Files searches the sessions, Search Everywhere opens Jump To…. Find and Find in Files are left alone while a card is
in the overlay layer (the palette, a picker), where they are typing. The menus and the palette show the alias's key
on the command's row (`AdeChrome.chordsWithAliases`, `CommandPalette.setChords`), and the palette names commands as
the menus do (`CommandPalette.setOwnTitles(AdeChrome::ownTitle)`: "Next Region", "Next Session"; W1). The menu bar
has a Help menu (W7): the ADE's guide page (`ade.help.guide`, `AppInfo.docsUrl()/ade`), Keyboard Shortcuts, and
Report a Problem… (`help.reportProblem`, the IDE's window over the ADE's, no IDE window needed). The composer chips'
tooltips list their commands with chords (`AdeChoiceChip.chordLines`), Send's names Enter, and the chips' menus open
upward (C19, C20).
| `ade.deleteSession`, `ade.showArchived` | None |
| `ade.newSideSession` | None; the Session menu, the palette and a chat row's menu ([ade-side-sessions.md](ade-side-sessions.md#as-built-s2)) |
| `ade.searchSessions`, `ade.transcript.find` | None; in the transcript, the keymap's find key opens its find bar |
| `ade.session.review`, `ade.session.openInIde` | None |
| `ade.commit` | None; the Branch menus and a recap button ([ade-worktrees.md](ade-worktrees.md#commit)) |
| `ade.session.merge`, `ade.session.cherryPick`, `ade.session.push` | None |
| `ade.session.handOffToWorktree`, `ade.session.handOffToProject` | None |

The chords are the tables in [ade-ui-design.md](ade-ui-design.md) ("Keyboard"), in all nine keymaps. Two rows of
those tables are not bound: `ade.openInIde` and `ade.wrapUp.primary` are not commands yet (the Diff pane's Enter and
the end box's buttons do that). `ade.showIde` shares
`window.openAde`'s chord, as before.

One keymap serves both kinds of window, and each registers only its own commands: the `ade.*` and `tool.ade*`
commands only in the ADE window. A chord whose command the focused window does not register is unbound there:
`KeyDispatcher` leaves the key to the focused control rather than swallow it with nothing done (a multi-key one says
it is undefined). So Ctrl+Alt+W in an IDE editor types nothing and runs nothing, and an IDE chord pressed in the ADE
reaches its text field. `CommandSweepFxTest` checks every chord against the union of a real IDE window's and a real
ADE window's registries; the IDE's menu bar still has to name the IDE's own commands.

The list of every key is the Command Palette narrowed to the commands that have one (`CommandPalette.showKeys`),
sorted by title. In the ADE, the keymap's Toggle Comment key opens it: there is nothing to comment, and the key reaches
the window's `KeyDispatcher` pre-dispatch hook before a text field could keep it, so it works from the composer. Each
row of the list's right-click menu is tagged with the command that does the same (MENU-05).

## Tests

- `TurnEvidenceTest` (pure, H6): a table of transcripts (an edit with no test is Not verified; an edit then a
  passing test Checked; a test then an edit Not verified; a failing test under a "fixed" claim Checks failed in the
  accent; a docs-only change no chip), the build and test commands it knows and those it does not, claims and
  hedges. `AdeTurnEvidenceFxTest`: the chip on a finished turn's footer, the accent, Ask the Agent to verify drafting
  without sending, the next turn taking the offer away, and no chip for a docs-only turn.
- `AdeStartScreenFxTest`, with the fake ACP agent: the start screen in the middle column with no session; Enter starts
  a session with the chosen project, base, worktree and agent, the keyboard then in its composer; the start screen and
  the dialog make the same request; a gone folder is said and starts nothing; New Session's chord over an open session
  shows the screen and Esc goes back to the composer; the Needs you and Recent cards open their sessions; the first
  run's cards stay, AI off holding Send; More options… and its command open the dialog; Start from an issue attaches
  the issue picked, names the branch (`-2` when taken) and titles the session after it.
- `AdeModePickerFxTest`, with the fake ACP agent: the chips list the agent's own modes and models and follow a pick,
  the agent's own switch and a config update; each chat and each side of the split view shows its own; a chip with
  nothing to pick is disabled with its reason; a pick for an agent released while idle applies as it resumes, before
  the prompt; Choose Mode, Next Mode and Choose Model on the focused chat; New session's mode and model in force before
  the first prompt and remembered per agent; a choice the agent does not offer falls back with a word; a chat's mode
  survives the window closing; a chat shown from its log shows its model and mode, and a pick there applies as it
  resumes; Auto is marked, not only coloured. `AdeAgentChoicesTest` covers the pure rules,
  `AdeStartChoicesSettingTest` the settings and their v212 → 213 migration, and
  `AdeNewSessionDialogLayoutFxTest` the dialog's rows.
- `AdeSessionsFxTest`, with the fake ACP agent:
  - a chat run with only the ADE open, and its record;
  - a write to a closed file kept in Local History first, with no IDE window;
  - archive and Undo;
  - resume in a new ADE window;
  - an IDE window's live chat shown from that window's session;
  - the session commands (pin, unread, rename, next/previous, delete of a live chat);
  - New session through its dialog;
  - closing with a turn running, and Stop;
  - the windowless place's host and ops;
  - an IDE chat added to the catalog once, and the sidebar's menu on it;
  - an untrusted folder's question, and a failed turn;
  - a chat an IDE window moved on from, opened here: shown from its own model (round 2, A1);
  - a chat whose agent here failed, resumed by an IDE window: Open shows it from there, with no second agent; a chat
    the ADE is still resuming counts as live for an IDE window (round 2, A2);
  - a plan comment held for a turn that died: in the composer, with no resume, shown or hidden (round 2, A4);
  - an IDE window closing ends the pane terminal of a folder only its chat worked in (round 2, K6).
- `AdeSplitViewFxTest`: the split opened beside a chat, the sidebar filling the focused side, the panes and the title
  following it, each side's composer, closing it; a chat refused on the other side (from the sidebar and from Open);
  the region cycle through both sides; the split, its chats, its focus and its divider restored from
  `ade-state.json`; a split whose chats are gone; the one chat shown with the split closed restored (M6 P7); both
  sides fitting their composer at 1280 px with a pane open, the pane narrowed and given back, and hidden, saying so,
  in a 1000 px window (M6 S2); the "pick a session" hint gone once the side has a chat (M6 W5); the ACC-01 name
  sweep over the split, its new side empty and with a chat on each side (M6 P3).
- `AdeIdleReleaseFxTest`, on the test's clock: a hidden idle chat released after the delay, still DONE, its transcript
  kept; no release while busy, waiting on a permission or shown (on either side); the least recently used idle chat
  released over the cap as another starts; a released chat resumed by a prompt, which is then sent, and by Open.
- `AdeIdleAgentsTest`: the delay, the delay counted from when the last view went, busy/pending/shown/stopped never
  released, LRU over the cap, the in-process agent not counted, the cap passed rather than releasing a busy chat.
- `AdeSessionDoneTest`: done chats after the others, pinned still first; Hide done with a filter and the archived
  view; a done top chat muted for its side session; the 50 × 500 timing with done marks
  (`PERF-BUDGET ade_sidebar.tree_50x500_done_us`). `AdeSidebarArrangeFxTest`: a row dragged onto either half of the
  closed split and onto either side of the open one, with its highlight; Esc and a release off the middle column drop
  nothing; the rows never reorder; Open Beside from the menus; Mark Done's dim, ✓, order, spoken text and echo, Hide
  done kept in `ade-state.json`, and a new turn clearing done. `SessionCatalogDoneTest`: schema 3, the clearing
  statuses, persistence and the downgrade copy.
- `AdeSessionListTest`: the tree's order and counts (projects in use, All projects, Other folders, No project), Needs
  you while a project is folded, pinned first, the filter on project names, the archived view, a removed project's
  chats, the Up/Down stops, and the 50-project / 500-chat timing guard (`PERF-BUDGET ade_sidebar.tree_50x500_us`).
  `AdeProjectsTest`: the mapping (exact root, subfolder, symlinks, missing folder, worktree, nested roots, remote).
  `AdeSidebarProjectsFxTest`: folds from the keyboard, a folded heading as a stop, Tab to the first chat, a heading's
  accessible text, its + and its menu's command rows. `AdeProjectsFxTest`: a project with no chats and its +, New
  session's Project combo and its default, a rename seen at once, Add as Project, a removed project, Open ADE on a
  project. `ProjectManagerListenerTest`: add, remove, rename and unsubscribe heard once.
- `AdeSessionListFxTest`: Other folders with no IDE project, pinned first, the filter, the archived view, Ready to
  merge's badge, the second line; the row's indicators: an open, merged, closed or draft pull request's icon, style
  class and tooltip; no pull request, no icon, and one not read yet dashed; the dot of each state and its spoken
  state; "…" under the pointer opening the row's menu; a pull request or readiness change drawing only its row; a
  click on the icon asking for the PR pane; one cluster width, titles ending before it, one row height at 260 px.
  `AdePrSessionsFxTest`: the row shows what the watch read, with no read of its own, and its icon shows the PR pane.
  `StyleContrastTest.theAdeRowIndicatorsStandOffEveryBundledThemesGround`: the hues at 3:1; M6 checks: a chat asking for trust under Needs you (S9), "unread" in a
  row's accessible text (P6), type-to-filter typed through the list with each key once (S14).
  `AdePautaChromeFxTest.theSidebarHeaderFitsItsDefaultWidth`: the header in a real ADE window, nothing cut short (S4);
  its name sweep covers a project's and a folder's heading and their buttons. `AdeSessionsFxTest`: the untrusted-folder test checks
  the chat shows as waiting on you while the trust question is open (S9).
- `AdeReadyToMergeFxTest`: a done worktree chat with unmerged commits is ready; git asked once per state, again on a
  record change or a refresh after 30 s; a git failure is not ready. `AdeWorktreesTest`: `unmerged` on a real
  repository.
- `AdeAttentionFxTest`, with the fake agent's plan request: the next waiting, round to the start; auto-advance after an
  answer, and none with it off, and its message's link turning it off; `ade.goToSession<n>`; notifications by kind
  and setting (posted to a list), and a click showing its chat; none for a chat on the split view's other side
  (`showing`); the waiting pill and title count.
- `AdeFindChordsFxTest`: Find and Find in Files from the composer, left to the palette while it is open; the palette's
  and menus' names and keys; the Help menu; View ▸ Settings… with and without an IDE window; keep-awake off mid-turn;
  the chips' and Send's tooltips and upward menus. `DesktopNotifierTest`: the clickable commands per OS.
  `AdeKeepAwakeSettingTest`: the setting's default, save and v215 file. `AdeSetupSettingsTest`: the branch prefix and
  archive on merge, defaults, save, a v218 file, and a v219 copy set aside by an older build restored with both.
  `AdePrSessionsFxTest`: archive on merge off keeps a merged session and says so once. `AdeSetupFxTest`: the branch
  prefix typed in the ADE's palette and refused when it is no Git prefix; the first-run screen's recent projects (most
  recent first, eight at most, a gone folder left out), their branch and accessible text, the digits and Other folder…
  opening New session on the folder, and the list gone once a session exists, archived or not.
- `AdeAlwaysAllowFxTest`, with the fake agent's `#runask` command request: an "Always allow in this project" answered in
  the ADE reaches `settings.json` (`AdeChatPlace.Owner.saveSettings`; ADE review round 2, P7).
- `LoopWatchTest`: each of the three rules, edits never a repeat, the ring's window, a changed file starting the
  20-call count again, reset on Let it run, the notes and the arguments' fingerprint. `AdeLooksStuckFxTest`, with the
  fake agent's `#loop` (the same call three times, the turn left open): the row, the waiting count and the dock's
  card; Nudge steering the note into a `steer` agent's turn and queueing it for a plain ACP agent; Let it run; Stop.
- `AdeAttentionPolicyTest`: the notification modes, the settings' defaults and leniency, keep-awake's hold and release.
- `power/SleepInhibitorTest`: the call chosen for each OS, the `off` switch, and the fall-backs over a fake native
  layer (a missing library logs once and holds nothing, a refused hold is asked again, a failed release still lets
  go, one thread survives a failure); the other OSes' real calls fail to bind and hold nothing.
- `power/LinuxSleepLockTest`: against the real logind, where one grants the lock: `systemd-inhibit --list` shows it
  while held and not after, and its descriptor is close-on-exec. Skipped otherwise.
- `KeymapsTest`: every keymap binds the ADE commands once, at the design's chords (`ade.toggleSplit` too, M6 S8).
  `KeyDispatcherTest`: a chord whose command the window lacks falls through. `AdeSplitViewFxTest`: the split's chord
  pressed in the window.
- `AdeSidebarKeysFxTest`: the list's keys, double-click and right-click rows; the composer's keys.
- `AdeComposerFxTest`, a bare composer: the `@` and `/` lists, history per chat, attachments per chat, paste and drop,
  the queue's rows and buttons, the context meter's warning, the effort chip.
- `AdeComposerSessionsFxTest`, with the fake agent: an attached file reaches the agent (`#attached`); the `@` list
  offers the folder's files and symbols; a prompt sent while a turn runs waits and goes as it ends; Send now stops the
  turn and goes first; Edit and Remove; a queue whose agent ended is held; usage and the agent's slash commands
  (`#usage`, `#commands`); the effort chip (`effort` scenario).
- `AdeMentionsFxTest`: Git changes first, files and symbols, no folder, a stale walk walked again.
- `AdeHistoryRecorderFxTest`: one copy for the same text; nothing kept for a new file, an encrypted file, or with
  Local History off.
- `SessionCatalogWritesTest`: two back-to-back remembers of one chat leave one record; the quit waits for a write
  still queued; a chat remembered in a worktree moves there, a private one stays; the IDE's rename and delete.
- `AgentChatsCatalogFxTest`, in a real IDE window with the fake ACP agent: a chat added, renamed, archived and deleted
  in the catalog shows in the Chats list (archived and never-run chats hidden); a rename and a delete in the IDE reach
  the catalog; a catalog row resumes in the IDE and stays one record.
- `CatalogChatsTest`: the row mapping (milliseconds to seconds, worktree folder, private folder), archived and
  never-run chats left out, and the one shared list following the catalog without events for status changes.
- `AgentLatestChatTest`: a chat with no folder is no project's, even one opened in the current directory.
- `AdeChatResumedFromIdeFxTest`: a chat the ADE runs, resumed from the IDE's Chats list and `--resume`, comes
  forward in the ADE and starts no second agent; a chat another IDE window runs is found there, but not by the
  window that runs it.
- Jump To… files and code (T5): `AdeJumpFilesFxTest`, in a real ADE window on a project with a `.gitignore`: the
  Files and In the code sections between the ranked rows and the transcripts, the ignored folder left out; nothing
  walked before a query nor searched before three characters; the next character interrupts the walk and the search
  for the last query; a line chosen opens the Files pane on its file at the line with the words selected, a file at
  its top; Alt+Enter mentions the line or the file; `/` lists the folder's two sections alone and searches no
  transcript; a cancelled `SearchService` search never answers; with "Use
  ripgrep" on, a stand-in `rg` is probed once and asked to search (and the walker answers when it fails), with it off
  it is never run.
  `AdeJumpFolderTest` (the name/path match, the order, the exact name leading among 1,500 matches, the walk's pruning and interrupt, a line's snippet and mark, the
  caps, the `#L` link a mentioned line sends) and `PaletteJumpTest` (which queries search the folder).
- Jump To… (P10): `AdeJumpFxTest`, in a real ADE window with three sessions and their logs: Ctrl+K opens and closes
  it; sessions (archived last, marked), projects and commands are ranked together; the sigils narrow the list; the
  words of another session are found and choosing the place shows that session with its very message found.
  `CommandPaletteJumpFxTest`: the transcripts are searched off the FX thread, a new query interrupts the last search
  and none of its places is listed, Enter before the rows land runs the first, and a palette with no source is the
  IDE's as it was. `PaletteJumpTest` (sigils, ranking), `AdeTranscriptSearchTest` (the scan, its bounds, escaped
  words, an interrupt), `KeymapsTest.jumpToIsCtrlKWhereItIsFreeAndSearchEverywhereEverywhere`, and the opt-in
  `AdeTranscriptSearchProbeTest` (the numbers above).

Stop needs the agent's session: pressed while the agent is still starting, it does nothing, as in the IDE.
