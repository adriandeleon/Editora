# ADE: the IDE's tools in the ADE window (plan, 2026-12-13)

Status: plan only, nothing built. adl took all nine decisions (D1–D9) as recommended on 2026-12-13
([Decisions](#decisions)).

adl asked which other IDE tools the ADE should have, with a UI made for the ADE rather than a copy of the IDE's tool
window. This plan answers with ten items (T1–T10) in three phases, a short "later" list and a list of tools that stay
in the IDE. The ADE's plan is [ade-plan.md](ade-plan.md); its side panes are in [ade-side-panes.md](ade-side-panes.md).

## What the ADE has today

The ADE window (master at `8784d50fa`) has eight side panes: **Diff**, **Plan** (with the Tasks lists folded in),
**Terminal**, **Files**, **Run** (tests, configurations and running apps), **Problems**, **PR** and **Preview**. It
also has Review mode, the ship track with Commit, Ctrl+K Jump To… and the decision dock. The IDE window has about 30
tool windows (`tool.*` commands) and services behind them that the ADE does not reach.

The ADE took the parts of the IDE that a session needs to finish its work. Several IDE tools that would help with
that are missing:

- **Debugging.** ADE chats get no debug tools. `WindowlessMcpBridge.debugState()` answers `INACTIVE` and
  `setBreakpoint` refuses with "Breakpoints need an IDE window" (`ui/WindowlessMcpBridge.java:357`, `:362`). This
  follows M2's decision 5, "DAP stays per window" ([ade-m2-project-services.md](ade-m2-project-services.md)). The
  `DapManager` is made per IDE window.
- **Coverage.** `CoverageParsers` reads LCOV, Cobertura and JaCoCo (`coverage/CoverageParsers.java:21`), and
  `CoverageCoordinator` finds the reports and reloads them after a run. Only the IDE's gutter, Project panel and Map
  show the results.
- **Local History.** It already backs per-hunk Undo and Rewind (`AdeRewind`: "Local History's version from before
  that turn"). But you cannot browse it, and one file cannot go back to an earlier turn on its own.
- **Code navigation.** The Files viewer is a read-only `CodeArea` with TextMate colours (`ui/AdeFilesPane.java:82`,
  `:199`). It has no outline, hover, go to definition or references, and you cannot quote a selection into the
  composer.
- **Search.** Jump To… lists sessions, projects, commands and transcript text (`ui/AdeJump.java:14`). It has no
  files and no text in the code.
- **What a session costs.** The Activity view (`activity/ActivitySampler`) is an IDE editor tab. `ProcessLabel`
  carries each process's `root` (`process/ProcessLabel.java:16`), and a session has its own worktree, so most
  processes could be counted per session. Nothing does that yet.
- **Setup problems.** Doctor checks JDKs, Node, debug adapters, browsers, the AI provider and more
  (`doctor/DoctorService`). The ADE's first run only lists the agents it found (`ui/AdeFirstRun.java:53`).
- **Leftovers in a change.** `TodoScanner` and `WindowlessMcpBridge.todoScan` exist. Nothing shows the TODO and
  FIXME lines a session added before it commits.
- **An app's output.** The Run pane's Show Log opens an agent-started app's log in the IDE window
  (`ui/AdeRunningSection.java:327`, `host.openInIde`), so you leave the ADE to read it. The log viewer's patterns
  and levels (`logviewer/`) are not used.
- **The branch's commits.** The PR pane counts the commits ahead of the base (`ui/AdePrPane.java:37`) but does not
  list them. `GitService.log` (`git/GitService.java:1339`) is there.

## The rule for bringing a tool over

A tool comes to the ADE when it helps with one of three questions: **what did this session do, is it right, and what
does the agent need from me?** When it does, it follows the ADE's existing rules:

1. **Scoped to the session.** It follows the shown session's folder (its worktree, else its project) and its change
   sets, never the whole project. This is the `AdeFolderPane` and `AdeTouchedFiles` pattern.
2. **A badge, never a popup** (decision D3 of [the redesign](ade-redesign-proposals-2026-12-12.md)). A finding
   changes a rail badge or a ship-track step. Nothing opens by itself.
3. **Ask the Agent drafts, never sends** (W24, `AdeAskAgent`, `AdeSessions.draftFromPane`).
4. **Free when hidden.** A hidden pane holds no listener, watcher, lease or timer. Badges are counted once per pulse
   and take no lease (`AdePaneHost.liveServices`). Every item below has a cost line, and each PR runs the per-change
   perf check ([performance.md](performance.md#per-change-check)).
5. **Read-only.** Editing stays in the IDE (a non-goal in [ade-plan.md](ade-plan.md)). "Open in IDE" is always one
   key away.
6. **The agent's tool and the user's view agree.** When the user gets a view, ADE chats get the matching MCP tool
   if they lack it. When an agent gets a tool, the user can see what it did.

## The items

Sizes as in the earlier plans: S up to 2 days, M up to a week, L more.

### Phase 1: small and independent

#### T5. Files and code text in Jump To… · S

- **IDE source:** Search Everywhere and Find in Files (`search/SearchService.searchDetached`).
- **In the ADE:** Jump To… gets two more sections, **Files** (names in the shown session's folder, gitignore
  applied) and **In the code** (text, from three characters on, as transcript search does). A result opens in the
  Files pane's viewer at the line, with the match marked. Alt+Enter on a result adds it to the composer as an `@`
  mention.
- **Agent side:** nothing new. `search` and `find_in_files` work windowless already.
- **Cost:** the file walk reuses `ProjectWalk` (the Files pane filter's, at most 500 matches, cancelled when the
  query changes). Text search runs off the FX thread on `SearchService`. Nothing runs until Jump is open and three
  characters are typed.
- **Tests:** `AdeJumpFilesFxTest`: the sections, a walk cancelled by the next character, a result opening the
  viewer at its line, the mention.

#### T7. A setup check before a session starts · S

- **IDE source:** Doctor (`doctor/DoctorService`, `DoctorPane`).
- **In the ADE:** New session and the first-run card run the Doctor rows a session in that folder needs: the agent
  CLI found and its version, `gh` or `glab` signed in with a token that works (the PR pane, Open PR and Auto-fix
  depend on it), a Chromium for Preview, and the language servers and JDK the folder's languages want (`DoctorNeeds`).
  A failure shows as one line under the folder field, with its fix and **Open Doctor** (the IDE's Doctor tab). It
  never stops the session from starting.
- **Agent side:** none.
- **Cost:** the probes already run concurrently, four at a time. They run only when the dialog opens, and the result
  is cached per folder for the app's life, cleared on Refresh.
- **Tests:** `AdeSetupCheckFxTest`: a missing CLI, an expired token (a fake `gh` that exits 1 on `auth status`), all
  well (no line).

#### T8. "Left behind" in the ship track · S

- **IDE source:** the TODO tool window (`todo/TodoScanner`, `TodoPatterns`).
- **In the ADE:** before Commit, the ship track gets a **Left behind** step. It lists the TODO, FIXME, XXX and
  `@Disabled`/`@Ignore`/`skip(` lines that this session's change sets added, not the ones already in the file. Each
  row opens the Diff pane at its hunk. **Ask the Agent** drafts "finish or remove these". It warns and never stops
  a commit (D6).
- **Agent side:** `todo_scan` gets an `added_by_session` flag, so the agent can check before it wraps up.
- **Cost:** scans only the added lines of the touched files, which `AgentChangeSets` already holds. It runs when the
  ship track shows, never on a timer.
- **Tests:** `AdeLeftBehindTest` (pure: added versus existing lines, patterns per language) and
  `AdeShipTrackFxTest` rows.

#### T9. An app's output inside the Run pane · S–M

- **IDE source:** the Run tool window and the log viewer (`logviewer/LogTail`, `LogPatterns`, `LogLevel`).
- **In the ADE:** Show Log on a running app opens its output **in the Run pane**, under the app's row, instead of in
  the IDE window. It shows the tail with levels coloured and filtered (Errors, Warnings, All). A stack trace's frames
  link to the Files viewer at the line. **Ask the Agent** on an exception drafts it with the trace and the 20 lines
  before it. An IDE run keeps its own Run tool window (Open in IDE).
- **Agent side:** none new. The agent wrote the log file itself.
- **Cost:** `LogTail` follows the file only while the section is open, and the list is capped at the log viewer's
  limit.
- **Tests:** `AdeRunLogFxTest`: tail, filter, a Java and a Python trace linked, a file that rotates.

#### T10. The branch's commits in the PR pane · S–M

- **IDE source:** Git Log and File History (`git/GitService.log`).
- **In the ADE:** the PR pane lists the commits ahead of the base, newest first. Each row shows the subject, the
  short hash and the time. Where a commit was made by a turn of this session (the transcript's tool call that ran
  `git commit`), it links to that turn. Enter opens the commit's diff in Review mode. A commit not made by the
  session shows "not from this session".
- **Agent side:** none.
- **Cost:** one `git log base..HEAD` when the pane shows and when `AdePrWatch` sees a new head. It is capped at 200
  commits.
- **Tests:** `AdePrCommitsFxTest`: the list, the link to a turn, a commit from outside.

### Phase 2: medium

#### T2. Untested changes · M

- **IDE source:** Coverage (`coverage/*`, `ui/CoverageCoordinator`).
- **In the ADE:** when a coverage report exists for the folder, the Run pane gets an **Untested changes** section: the
  changed lines (from the change sets) that the report has no hits for, grouped by file. The Diff pane marks those
  lines in its gutter. The Run rail badge adds "N untested". **Ask the Agent** drafts "add tests for these lines",
  naming the lines. The section says how old the report is. A report older than the session's last change to a file
  is marked stale for that file, not hidden.
- **Agent side:** a new `coverage_of_changes` MCP tool (read-only) returns the same list, so the agent can check its
  own work. This fits the repository's rule of a regression test for every fix.
- **Cost:** reuses `CoverageFiles.find` and its no-reparse-if-unchanged cache. It reads reports only for a folder
  whose Run pane or badge is live, and intersects only the touched files.
- **Tests:** `AdeUntestedChangesTest` (pure: change sets × report, stale marking, LCOV/Cobertura/JaCoCo fixtures)
  and `AdeRunPaneCoverageFxTest`.
- **D2:** read existing reports only (recommended), or also offer **Run Tests with coverage**?
- **As built** (2026-12-14). `AdeUntestedChanges` is the pure core: the change is read from Git as Left behind reads
  it (T8, `AdeLeftBehind.baseOf`: a worktree session's branch against where it left its base, committed and not, else
  what is uncommitted), not from `AgentChangeSets`, so it survives a restart and covers every turn, as T8 found. Each
  added line the report counts as missed is untested; a partly covered line ran. Stale is per file: the file's time
  on disk against the report written for the module that holds it (`CoverageFiles.folderOf`), else the newest. A
  source file of the report's languages that the report never mentions (not a test) is listed as "not in the report",
  not counted. Reports are kept read per folder (the two last) and parsed again only when `CoverageFiles.find` sees
  a new or changed one. With none, `hint` names the build's command (D2). One `AdeUntestedWatch` per window reads for
  the session shown, only while the Run pane's section, the Diff pane or the rail badge listens: when it starts
  listening, on the end of a turn, of a test run in the folder and on a branch move. The Diff pane's change is one
  style class on the added lines (`coverage-missed`), none in the One commit scope. `coverage_of_changes` is a window
  tool (`McpChats.TOOLS`), so the Editora Agent has it too. Tests: `AdeUntestedChangesTest`,
  `AdeRunPaneCoverageFxTest`, `AdeDiffPaneFxTest`, `McpChatsTest`, `EditoraAgentSessionToolsTest`.

#### T3. A file's history by turn · M

- **IDE source:** Local History (`history/HistoryService`, `HistoryRevision`).
- **In the ADE:** a file row in the Diff pane gets **History**. It shows a strip of the session's turns that changed
  the file ("before the session", turn 1, turn 3, …, "now"), and versions changed outside the session in between
  ("changed outside", from Local History). Choosing two points shows their diff. **Restore this file to here** puts
  that one file back, with a Local History copy first, without rewinding the chat.
- **Agent side:** the next prompt carries a one-line note that the user restored the file to before turn N (D3), as
  for any change made outside the agent, so it does not overwrite the restore from memory.
- **Cost:** reads `HistoryService` revisions for one file when History opens. Nothing is recorded that is not
  recorded now. `AdeRewind` already finds the version from before a turn.
- **Tests:** `AdeFileHistoryFxTest`: the strip, a restore with its history copy, the note in the next prompt, a file
  changed outside.
- **As built (2026-12-15):** D3 as taken. `AdeFileHistory` is the pure core and `AdeFileHistoryPanel` the panel, shown
  in the Diff pane list's place by **History** on a file row a turn changed (`H`, `ade.diff.fileHistory`, the row
  menu). A turn's text before it is the change sets', else its start checkpoint's (H4), else Local History's version
  from before it (`AdeRewind.pick`, as Rewind finds it). The change sets keep no text after a turn, so the text a turn
  left is its end checkpoint's, else the first later version with the hash the agent left (`AgentRewindBook.Mark.after`):
  without a repository, a turn whose text was changed before anything copied it shows as not kept. "Changed outside"
  is every later version that differs from the point before it: Local History copies saved while no turn ran (at most
  50, the newest) and the next turn's text before it; a restore back to a turn keeps the versions it replaced on the
  strip. Restore files a `REASON_RESTORE` copy through `AdeHistoryRecorder` (its answer is moved to the FX thread: it
  comes on the config writer's once a copy is written), then `AgentSession.putBack`, and joins one line to the chat's
  `rewindNote`. History reads only when it opens, after a restore and when a turn ends while it shows; it waits for a
  turn's end checkpoint still being written (`AdeTurnCheckpoints.settled`). A hidden pane closes it. No MCP tool: the
  agent has `local_history` already. Tests: `AdeFileHistoryTest` (pure) and `AdeFileHistoryFxTest`.

#### T4. Code navigation in the Files viewer · M

- **IDE source:** Structure, hover, go to definition, references, and Ctrl-hover links.
- **In the ADE:** the Files viewer stays read-only and gets:
  - an **outline** strip above the text (the folder's LSP `documentSymbol`, else the structure provider);
  - **hover** and **Ctrl+click to definition**, which opens the target in the same viewer with a back button;
  - **references** in a list under the viewer;
  - **Quote in composer** (Ctrl+L, Antigravity's key), which puts the selection in the composer as a fenced block
    with its path and lines.
- **Agent side:** none. The agent's `definition`, `references` and `hover` already work windowless.
- **Cost:** LSP only through the folder's lease, taken while the viewer shows a file and released when it hides
  (`AdePaneHost`). The heavy-server slots and cold-index queue apply
  ([ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md)). Without a running server, outline falls back to the
  structure provider and the rest is greyed, with a reason.
- **Tests:** `AdeFilesNavigationFxTest` with the fake LSP server the Problems tests use.
- **D4:** confirm the viewer stays read-only.
- **As built (2026-12-14):** `ui/AdeFilesNavigation` holds it all, beside the viewer in `AdeFilesPane`. The strip
  over the text has Back, the outline (a menu button named by the symbols the caret is in, "Main › run") and **Quote**,
  and says on its right why hover, definition and references are greyed: no server for this kind of file, servers off
  in Settings, none for this folder, did not start (not installed, or the folder not trusted), or starting (a heavy
  slot or the cold-index queue may hold it). The file is opened on the folder's headless manager as
  `WindowlessMcpBridge.serve` opens it, and closed when another file shows; a file the agent changed is sent its new
  text. A file no server serves takes no lease. While a server starts, readiness is checked once a second, only while
  its file shows. Hover is the IDE's hover card (`HoverCard`) under the resting mouse, or at the caret from the keymap's
  key. Ctrl+click (⌘-click) and the keymap's Go to Definition go to one definition, or list several; a library's class
  file says to open the IDE. References list under the viewer with their lines (at most 500), read off the FX thread;
  Enter or a click opens one. Back keeps 50 places and forgets them when the pane hides. The viewer runs the keymap's
  `lsp.gotoDefinition`, `lsp.findReferences`, `lsp.hover` and `nav.back` itself (`KeyDispatcher.HANDLED_COMMANDS`),
  and claims Ctrl+L / ⌘L (`CLAIMED_KEYS`), so Emacs's `C-l` recenter and VS Code's select-line do not reach it there.
  Quote in Composer is also the command `ade.files.quote` (palette and the viewer's menu); the quote goes through Ask
  the Agent's path (`AdePanes.ask`), after what is written, unsent. The gutter is `ui/AdeViewerGutter`, a list of
  columns with the line numbers first; the debugger's breakpoint column is meant to be added there with
  `AdeViewerGutter.add`. Tests: `AdeFilesNavigationTest` (pure) and `AdeFilesNavigationFxTest` (the fake server).

#### T6. What each session costs · M

- **IDE source:** Activity (`activity/ActivitySampler`, `ProcessTree`, `ui/ActivityCoordinator`).
- **In the ADE:** the session header's menu gets **Activity…**, a popover listing the session's processes: the agent
  CLI and its MCP relay, the language servers on its folder, its browser tab's renderer, running apps and terminals.
  Each shows CPU and memory, with a total. **Release** frees what the session holds while idle (`AdeIdleRelease`'s
  path, now on demand). The sidebar's row tooltip gets the total. A window-wide view lists all sessions by memory,
  heaviest first.
- **Agent side:** none.
- **Cost:** the sampler runs only while the popover or window view is open, at the Activity tab's rate. Processes
  are matched to sessions by `ProcessLabel.root` under the session's folder. Processes started for a chat with no
  root (the agent CLI, the relay) need a session id on their label, which is an additive field.
- **Tests:** `AdeSessionActivityTest` (pure: grouping by root and session id, a shared language server counted once
  and marked shared) and `AdeSessionActivityFxTest`.
- **D5:** where it lives.
- **As built (2026-12-14):** D5 as taken. ⋯ → **Activity…** (`ade.session.activity`) opens `AdeActivityPopover`
  under the header; **Session: Show Activity of All Sessions** (`ade.activity.all`, in Jump To…'s commands and Session ▸
  Agent, with Show Activity) opens the same popover as the window's list; the sidebar row's tooltip says
  the total. `AdeSessionCosts` owns the window's sampler (`ActivitySampler`, one virtual thread
  `ade-activity-sample` at `ActivityCoordinator.SAMPLE_MILLIS`) and runs it only while a popover shows. The row's
  tooltip never starts it: it says the last figure while it is fresh, else asks for one sample off the FX thread (at
  most one at a time). `AdeSessionActivity` groups a sample: by `ProcessLabel.sessionId` (new, additive; set by
  `ProcessAcpTransport` and `ClaudeCodeAgent.Config` from `AgentSession.Place.chatId()`), else by the root under the
  deepest session folder that holds it (a worktree's language server is its session's, not the project session's),
  the Terminal pane's shells (untracked) by the folder the pane opened them for, and the app's browser
  (`ChatBrowsers.PROCESS_ID`) to every session with a tab. The agent's children are listed under it (the relay is
  the child running `editora mcp`). A process two sessions match is listed in both, marked shared, kept out of each
  session's own figure, and counted once in the window's total. Release is `AdeIdleRelease.releaseNow`: the idle
  release's path on demand, refused with a reason while a turn runs or something waits. Not done: the browser's
  renderers are not told apart per tab (it is one browser shared by the sessions with a tab), and a language
  server's own lease is not released (it belongs to the folder, not the session).

### Phase 3: large

#### T1. Debugging from the ADE · L

- **IDE source:** the debugger (`dap/DapManager`, `ui/DebugCoordinator`, `DebugPanel`). It is on par with the big
  IDEs, and the ADE has none of it.
- **In the ADE:**
  - a **Debug** side pane (the ninth): threads and stack, variables of the selected frame (expandable, read-only),
    watches, and Continue, Step over, Step into, Step out and Stop. Its keys come from the IDE's debug keymap;
  - a **Paused** card in the transcript when a session the agent or the user started stops, with the frame and the
    line. Clicking it opens the pane. The rail badge shows the paused state;
  - **Debug** on a failed test in the Run pane, and on a configuration, starts a session on the folder.
    **Ask the Agent** on a frame drafts the stack and variables;
  - breakpoints set from the Files viewer's gutter (T4). They are stored in the shared `BreakpointStore`, so the IDE
    window on the same folder shows them too.
- **Agent side:** ADE chats get `debug_test`, `debug_state`, `evaluate`, `debug_step`, `debug_stop` and the
  breakpoint tools, today hidden by `McpBridge.hasWindow()` (`mcp/McpBridge.java:490`). An agent that pauses a
  session shows the Paused card like the user's.
- **What has to change:** a `DapManager` per folder, leased like LSP through M2's project services, with its listener
  routed to the ADE pane instead of `DebugPanel`. Breakpoints from `BreakpointStore` instead of open buffers. When an
  IDE window has the folder open, it owns the debug session, and the ADE shows it with "Debugging in the IDE window".
  This reopens M2's decision 5, so T1 starts with a design doc (as M2 did) and no code before adl reads it.
- **Cost:** nothing until a debug session starts. The lease pins the folder's language server while debugging, as
  the IDE's does (`lsp/LspManager.java`, the debug lease).
- **Tests:** the per-language debug samples (`samples/debug/*`) driven from the ADE, at least Java, Python and Node,
  plus `AdeDebugPaneFxTest` and an agent `debug_test` round trip through the windowless bridge.
- **D1:** windowless debugging, or "Debug in IDE"?

### Later

- **A map of the session (Project Map).** Cards for the files and symbols the session touched, with their calls and
  references, to see a change's reach before review. `show_on_map` is hidden in the ADE today. L.
- **Endpoints (Spring Boot and HTTP Client).** A list beside Preview with the app's mappings and the folder's
  `.http` requests. A row opens in Preview or sends the request and shows the response. The Spring tools are hidden
  windowless (M2 decision 6). M.
- **Watch a session together (Collaboration).** Share a session read-only with a guest. It builds on the live
  collaboration transport. L.
- **Remote folders** are planned already in [ade-remote.md](ade-remote.md) (gap G8).

### Stays in the IDE

Editing and its helpers (formatting, macros, snippets, Vim, multiple carets, Undo history), Bookmarks and Notes, the
Maven and Gradle tool windows (the Run pane already starts their configurations), Markdown lint, External Tools, the
plugin manager, and Settings beyond the ADE's own switches. They all belong to the editor, and the ADE has no second
editor (non-goal in [ade-plan.md](ade-plan.md)). "Open in IDE" covers them.

## Order and pull requests

One PR per item against `master`, each with its catalogs (11 languages), user guide section
(`user-docs/guide/ade.md`), CHANGELOG line, a test that fails without it and the per-change perf check. Phase 1's
five items touch different classes (Jump, New session, ship track, Run pane, PR pane), so they can run in parallel
worktrees. Their only shared files are the catalogs and the CHANGELOG, so let one merge before re-merging the next.
Phase 2 next: T2 and T3 both touch `AdeDiffPane`, so T2 goes first. T4 comes before T1 (T1's breakpoints use T4's
gutter). T1's design doc can start any time.

| Phase | Items | Size |
|---|---|---|
| 1 | T5 Jump files and text, T7 setup check, T8 Left behind, T9 app output, T10 commits | 5 × S |
| 2 | T2 untested changes, T3 file history by turn, T4 code navigation, T6 session cost | 4 × M |
| 3 | T1 debugging (design doc, then build) | L |

## Decisions

adl took every recommendation on 2026-12-13. T1 starts with its design doc, which reopens M2's decision 5.

| # | Question | Taken (recommended) | Alternatives not taken |
|---|---|---|---|
| D1 | T1: should the ADE debug on its own, or hand debugging to an IDE window? | **On its own:** a per-folder `DapManager` lease, its own Debug pane, and an IDE window on the folder owning the session when it is open. Design doc first. | "Debug in IDE" opens the IDE window on the folder and debugs there. It is cheap, but you leave the ADE, and agents still get no debug tools. |
| D2 | T2: run coverage, or only read reports? | **Read existing reports only** in v1. Say where a report comes from when there is none (Maven/JaCoCo, coverage.py, c8). | Add **Run Tests with coverage**, which needs per-build-tool flags. |
| D3 | T3: tell the agent about a single-file restore? | **Yes:** one line in the next prompt, as for any change made outside the agent. | Say nothing. The agent may then put the file back from memory. |
| D4 | T4: the Files viewer stays read-only? | **Yes.** Navigation and quoting only. Edits open the IDE. | Allow small edits, which is a second editor and against the plan's non-goal. |
| D5 | T6: where does a session's cost show? | **Header menu popover, plus the total in the row's tooltip, plus a window-wide list from Jump To…** | A column on every sidebar row: always visible, but the sampler would then always run. |
| D6 | T8: should Left behind block a commit? | **Warn only.** | Block until each row is answered. |
| D7 | T5: search the shown session's folder, or every project? | **The shown session's folder** (its worktree). | Every project in the sidebar: slower and noisy. |
| D8 | T7: what happens on a failed setup check? | **One line with its fix, and Open Doctor.** It never blocks a start. | Block New session on a missing agent CLI only (it cannot start anyway). |
| D9 | T9: where does an agent-started app's log show? | **In the Run pane**, under the app. | Keep opening it in the IDE window, as today. |

## Non-goals

Editing in the ADE; any tool window copied as it is; tools that need a window's tabs or caret; anything that runs
while its pane is hidden.
