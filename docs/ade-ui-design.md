# ADE window: visual design

Status: design for M3 (the ADE window) and M4 (its side panes), both built; the visual system (below) since
2026-12-12.

The mockups are on the design canvas **[Editora ADE: window design](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP)**.
It has 13 screens in Editora Light and Editora Dark. Each screen has a sticky note with a numbered legend for
its pins. The canvas uses the Caret & Ink tokens of the Editora UI Kit, Inter, and JetBrains Mono. Every chord
on it is the CUA keymap's. The app shows the active keymap's chord there (KBD-13).

## Screens

| # | Artboard | What it shows |
|---|---|---|
| 1 | [Main](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-Main) | 5 sessions in 3 projects. One is working: pinned task list, tool cards, the thinking row, Stop. |
| 2 | [Permission](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-Permission) | A session waiting on a permission card. It also shows the waiting count, the amber echo, and the sidebar row. |
| 3 | [WrapUp](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-WrapUp) | End of turn: task list done, turn summary, the wrap-up card with one question. |
| 4a | [PaneDiff](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-PaneDiff) | Diff of the worktree against its base. Each hunk has Keep and Undo. It also shows review comments and the line that opens in the IDE. |
| 4b | [PaneTerminal](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-PaneTerminal) | Terminal in the session's worktree, with tabs and Open in IDE terminal. |
| 4c | [PaneFiles](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-PaneFiles) | Worktree tree with Git letters and a read-only viewer. Open in IDE is the way out. |
| 4d | [PaneProblems](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-PaneProblems) | Diagnostics, filtered by default to the files this session touched. Each has Fix with agent. |
| 4e | [PaneRunTest](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-PaneRunTest) | The last run, test tree with failures first, and the failure with Ask agent to fix. |
| 4f | [PanePR](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-PanePR) | PR with CI checks (Forge layer, ChecksPoll), a failed shard, Ask agent to fix, and Re-run failed. |
| 5 | [NewSession](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-NewSession) | New session dialog. Fields: project, worktree switch with base branch and branch name, agent, model, approval mode, first prompt. |
| 6 | [Empty](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-Empty) | First run: the ways in with their chords, recent projects (1–9), and the agents found on this machine. Since P5 the start screen ("Start screen", below). |
| 7 | [Split](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-Split) | Two sessions side by side. One is working and one is waiting on its card. |
| 8 | [SideBySide](https://claude.ai/artifact/7yDZssLXcbLtrgmBXHhCaP#artboard-SideBySide) | ADE and IDE windows side by side. Clicking a diff line opens the IDE at `FindBar.java:142`. |

The dark versions are on the canvas's Dark page, at the same places.

## Layout

The window has three columns: the sessions sidebar (260 px; the IDE's projects as headings, each with its sessions,
under a Needs you group, see [ade-projects.md](ade-projects.md)), the transcript (fluid, 640 px minimum), and one
side pane (420–560 px) next to a rail of 8 pane buttons. Since P7 the side pane is closed until asked for, each session
keeps its own, and below 1,100 px it lies over the transcript instead of squeezing it (see "The side pane and its
rail" below). The header bar carries the menu (WIN-03), the small "ADE Alpha" mark, the waiting count, and Show IDE
window; it names no session (P9, below). The status bar's left side is the echo area (WIN-16).

### The session header

Since 2026-12-12 (P9 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), "One header, not three rows of
chrome"). The session header above the transcript (`AdeSessionHeader`) is the one place that names the session shown.
It is one row of about 44 px:

![The ADE window with the one header, light](images/ade-redesign-2026-12-12/p9-window-after-light.png)

| Part | Is | Does |
|---|---|---|
| Title | the session's title, 15 px bold | A click, Enter, Space or F2 edits it in place: Enter saves (as a title set by hand, so the agent's own title leaves it), Esc cancels, leaving the field saves. Session ▸ Rename Session… still asks in a dialog. A long title ends in "…"; its tooltip keeps it whole. |
| Breadcrumb | `project · branch ← base` (a project-folder session: `project · branch`) | Opens the Branch actions: Copy Branch Name (the old branch link, also a command, `ade.session.copyBranch`), Commit…, Merge, Cherry-pick, Push, Open PR…, Fix Checks (only while a check fails), the hand-offs, Open in IDE. Its tooltip says where the session works ("Worktree on X, cut from Y."), which the status bar no longer repeats. |
| State pill (`AdeStatePill`) | Working with the turn's time, Needs you, Done, Failed, Idle | The record's status, in the colours of the table below. The clock ticks once a second only while the session works and the header shows; it changes its own label alone (a `SteadyLabelBox`), so a tick lays out nothing else. |
| Ship track (`AdeShipTrack`, P8) | Review · Committed · PR open · Merged, after the pill | A worktree session only. See "The ship track" below; Outside the task (H8), then Left behind (T8), warn between Review and Committed while they have rows. |
| Usage ring (`AdeUsageRing`) | the share of the Claude plan's window nearest its limit | Shown only for a session whose agent bills the plan (C16); its tooltip has every window's figure. The sidebar's foot keeps its full display. |
| Review | Review with a badge counting the files changed against the base | Opens review mode over the middle column (P8; again goes back). The `+N −M` counts are in its tooltip and in the header's accessible text. |
| ⋯ | every action the header has | Rename Session, Review, the Branch submenu, the Chapters submenu, the parent and the side sessions, Add Folder…, Tools and MCP Servers…. Each row runs the command the Session menu and the palette run, with its chord. |

The title wins the width: it keeps 40 % of the row (its whole text, when that is shorter) before the breadcrumb gets
any. The breadcrumb shrinks first: its branch is cut in the middle (`agent/fi…ar-wait`), then `← base` goes, then the
project; its tooltip and accessible text keep it whole. Narrower still (a split view's side), the header gives way: the
merged note, the ship track (to its current step's chip alone), the usage ring, the side sessions and the parent, then
Review (still in ⋯). The state pill and ⋯ always stay, and so does the current step's chip.

### The ship track

Since 2026-12-13 (P8 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), "Review mode and a ship
track"). A worktree session's header says where its branch is on its way to merged, after the state pill:

![The ship track at the full width, light](images/ade-redesign-2026-12-12/p8-track-wide-light.png)

The pill is the first step, **Working**; the four after it are small round chips (`AdeShipTrack`). A step passed is the
accent's tint with the accent's ink, the step now is the accent with its emphasis ink, a step to come is the frame's
tone with muted ink. Each chip's accessible text says its place in words ("Review: now", "Committed: not yet"), and the
track's says "Ship track: Committed, step 3 of 5", so colour is never the only signal (ACC-05).

The step is worked out each time, never stored (`AdeShipTrack.current`):

| Step | When |
|---|---|
| Working | a turn runs or waits on you; or nothing is changed yet |
| Review | files are changed against the base and some are uncommitted |
| Committed | files are changed against the base, every one committed |
| PR open | the session's pull request is open, a draft, or not read yet |
| Merged | the pull request merged, or the branch went back into its base from the header with nothing changed since |

A closed pull request goes back to what the branch holds. The files come from the header's own count against the base;
how many are uncommitted is a second `git` read against `HEAD`, made only when the first found something, at the same
quiet moments as the counts (`AdeSessionHeader.refresh`). The pull request is the sidebar row's, as the window's watch
last read it: a new read of the watch moves the track (`AdeSessionHeader.prChanged`) with no read of its own.

**Review** and **Committed** open review mode; **PR open** and **Merged** open the PR pane. The chips are out of the
Tab order: the header's Review, ⋯ and the commands reach the same. A project-folder session has no track: it has no
branch of its own to ship.

Narrow, the title still wins: the track gives way as the header's other parts do, but to the current step's chip
alone rather than to nothing (nothing while the step is Working, which the pill already says).

#### Left behind

Since 2026-12-13 (T8 of docs/ade-ide-tools.md). Between Review and Committed, an amber chip, **Left behind: N**, shows
while the session's change added TODO, FIXME, XXX, HACK or NOTE comments or skipped tests, and hides when it added none.
It is a warning and not a step: the track goes on to Committed, and Commit is never stopped (D6).

What counts (`AdeLeftBehind`, pure):

- **Only lines the change added, read from Git.** The list comes from the branch's diff against where it left its base,
  committed and uncommitted: the header's own reading for its counts (the Diff pane's Branch scope,
  `AdeSessionHeader.countedFrom`), so it costs no read of its own and survives a restart (`AdeLeftBehind.fromDiff`).
  Only the diff's added lines count: a marker the base already had is not listed, and neither is one the change only
  moved or re-indented within its file (its stripped text is among the lines the file's diff took out). A new or
  untracked file counts every line; a binary one none.
- **The comment keywords** TODO, FIXME, XXX, HACK and NOTE, matched as the TODO tool window matches them
  (`TodoPatterns.defaults`, `TodoScanner`: whole word, case-sensitive). DONE, the window's "marked done" state, is not
  left behind.
- **Test skips:** JUnit's `@Disabled…` and `@Ignore`; pytest's `@pytest.mark.skip`/`skipif`/`xfail` and
  `pytest.skip(`; unittest's `@unittest.skip…` and `.skipTest(`; Jest, Mocha, Vitest and Jasmine's `it.skip(`,
  `test.skip(`, `describe.skip(` and `xit(`/`xdescribe(`/`xtest(`; Go's `t.Skip(`; Rust's `#[ignore]`.

At most 200 rows, within what the reading holds (`GitChanges.MAX_FILES` files, `MAX_LINES` lines each). The chip's menu
lists up to 20 rows ("TODO · src/App.java:12 · // TODO handle null", the rest counted); a row opens the Diff pane in
its Branch scope with the hunk that holds the line selected (`AdeDiffPane.reviewLine`; the file's row when no hunk
holds it, say after a Keep folded it). **Ask the Agent to Finish or Remove These** drafts the list into the composer
(`AdeSessions.draftFromPane`), never sending it. The prompt (`ade.leftBehind.prompt`) asks the agent to finish or remove
each one, but to keep a NOTE comment that only explains something, and never to skip or disable a test to make it
pass.

The **Commit** question says the same count in a line of its own ("Left behind: 3. …"), read again from Git as it
opens, off the FX thread with the commit's plan; Commit stays enabled (see [ade-worktrees.md](ade-worktrees.md#commit)).
A project-folder session, which has no track, reads what is uncommitted there instead: what its commit takes
(`AdeLeftBehind.baseOf`).

**Cost.** No Git read of its own on the track: the list is worked out off the FX thread (`AdeLeftBehind.SITE`) from the
reading the header made for its counts, at the moments it reads them (a session shown, a turn's end, a quiet moment
after files change), and only when that reading found files changed against the base: never on a timer, and never for
a project-folder session. The Commit question and `todo_scan` make one reading each, off the FX thread, through the
window's Git (`AdeLeftBehind.await`).

**The agent's side.** `todo_scan` takes `added_by_session: true` from an ADE chat's agent and returns the same list in
its own shape (file, line, col, keyword, text), so the agent can check before it wraps up
(`McpChats.Sessions.leftBehind`, `AdeSessionTools.leftBehind`): its worktree's branch against its base, else what is
uncommitted in its folder. The flag is optional and additive; a client that is no
ADE chat's agent gets an error saying so, never the project's scan in its place.

![The ship track collapsed to its current step in a narrow header, light](images/ade-redesign-2026-12-12/p8-track-narrow-light.png)

#### Outside the task

Since 2026-12-13 (H8 of the ADE harness plan, `docs/ade-harness-wants.md`). Before Commit, between Review and
Committed, an amber **Outside the task: N** chip shows while some of the files the session changed look unrelated to
its task (`AdeOutsideTask`). A file is listed, with every reason it has:

| Reason | When |
|---|---|
| Risk list: *group* | the project has `.github/risk-paths.txt` and the path is in one of its `[group]`s, read as the `Risk review` check reads it (`*` stays in a directory, `**` crosses them, a `!` line takes paths back out) |
| CI, build or release config | `.github/workflows/**`, `.github/actions/**`, `.gitlab-ci.yml`, `Jenkinsfile`, `pom.xml`, `build.gradle*`, `package.json`, `Cargo.toml`, `pyproject.toml`, `Makefile`, `Dockerfile*`, compose files, release configs and the like, by path |
| Lockfile | `package-lock.json`, `yarn.lock`, `pnpm-lock.yaml`, `Cargo.lock`, `go.sum`, `poetry.lock`, `Gemfile.lock` and the other package managers' locks |
| Generated file | `*.min.js`, `*.min.css`, source maps, protobuf and Dart output, `*.generated.*`; anything under `node_modules/`, `generated/`, `__generated__/`, `__pycache__/`, `.next/` …, or under a top-level `target/`, `build/`, `dist/`, `out/` or `coverage/` (only at the top: `src/…/build/` is often source) |
| Formatting only | a modified file whose every hunk removes and adds the same text once all whitespace is left out: indentation, spacing, re-wrapped lines, blank lines, line ends |
| Not in the plan | the session has a plan that names any of the changed files, and it does not name this one by path, file name or name without the extension, as a whole word, case left out |

The plan is every plan the chat had since it was last cleared: the task lists (each turn's last) and the plans that
waited for approval. A plan of tasks that names none of the changed files says nothing about which files are in it,
and would list them all, so it is left out.

The chip's menu has a submenu per file, "path · reasons", with **Undo File** and **Keep**. Undo File puts the file back
as the base has it, the Diff pane's way (`AdeDiffPane.undoHunks`: the file's text read off the FX thread, every hunk of
the branch's diff reverted, one undoable edit in an open buffer or a Local History copy before the write, Undo in the
echo area). A file new on the branch is not offered (it would only be emptied), nor a binary file or a diff cut short;
the row says why. **Keep** hides the row for the session for as long as the window is open. The step warns only: the
track's step stays where it was and Commit is never stopped. Narrow, the chip goes with the other steps.

Cost: none of its own on Git. It reads the header's own reading of the branch against its base (the counts' reading),
when that reading found files, at the same moments as the counts, never on a timer. The risk list's read and the
classification run off the FX thread (`OffFx`, site `AdeOutsideTask.read`); the plan text is a replay of the chat's
transcript on FX.

### Review mode

Since 2026-12-13 (P8, decision D4). Review in the header, a turn's Review, the Diff pane's Open review and the track's
Review step lay review mode over the middle column: the files on the frame at the left, the wide diff on the paper,
and a summary column on the frame at the right with Send N comments, Mark all reviewed, the drafted commit message,
and Commit…, Push… and Open PR…. The side pane column closes while it shows and comes back as it was on Esc; the
sidebar and the rail stay. What each column does is in [ade-side-panes.md](ade-side-panes.md#review-mode-p8).

![Review mode with a comment under its line, light](images/ade-redesign-2026-12-12/p8-review-light.png)

![Review mode, dark](images/ade-redesign-2026-12-12/p8-review-dark.png)

The summary column alone, light and dark: the last reply's summary, Send N comments (accent once one waits), Mark all
reviewed, the drafted commit message with Draft again, then Commit… (accent), Push… and Open PR….

![The summary and commit column, light](images/ade-redesign-2026-12-12/p8-commit-light.png)
![The summary and commit column, dark](images/ade-redesign-2026-12-12/p8-commit-dark.png)

Review mode's diff lines carry their number in the new text at the head of the line's own gutter (`  23 + `), not in
a label beside it: a line stays one node, as in the Diff pane, so a wide cell costs no more to build. Measured on a
5,550-line diff (50 files, 200 hunks), median of 7, four rounds: scrolling through it takes 1,008–1,063 ms in review
mode against 1,010–1,052 ms in the Diff pane; opening takes 49–59 ms against 32–45 ms, the difference being review
mode's own columns (the wide diff alone opens in 36–42 ms). A first cut with a gutter label and a row box per line
scrolled 40 % slower.

A review comment under its line is drawn in the keyboard's periwinkle wash (`-state-key-bg`, with a `-state-key` rule
on its left), as the mock-up's comment bubble: periwinkle is for keys and for review comments, never for state.

### Status of a session

| State | Glyph | Colour | Why |
|---|---|---|---|
| Working | ring spinner | accent (teal) | It is activity, not a judgement. |
| Waiting on you | `!` in a circle | amber | Amber means "not durable yet" (ICON-18). Nothing is applied until you answer. |
| Done | ✓ | muted grey | Green means only "verified" (ICON-18). A finished turn is not proof of anything. |
| Failed | ⊗ | danger (red) | An error. |
| Ready to merge | ↑ | violet | Done, with commits its base lacks; not green, which means verified. |

**This changes the plan:** the plan doc says blue for done and green for ready. Blue is diff-modified in
the kit, and ICON-18 forbids green as decoration. Each state also has its own shape, so colour is never the
only signal (ACC-05). A bold title means the session is unread.

**Since 2026-12-13 (P6) the state glyph leads the sidebar row**; see "The sidebar's rows" below. From 2026-12-10 to
P6 the row drew these in a trailing cluster after Claude Code Desktop. The pull request's icon takes GitHub's state
colours (open green, merged purple, closed red, draft grey) because adl asked for that convention; the green there
names a forge's state, as GitHub shows it, not a verification by Editora.

### The sidebar's rows

P6 of [ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md); the details, keys and tests are in
[ade-sessions.md](ade-sessions.md), "The sidebar's rows".

| Before (feat/ade, 2026-12-12) | After (P6) |
|---|---|
| ![Before, light](images/ade-redesign-2026-12-12/p6-sidebar-before-light.png) | ![After, light](images/ade-redesign-2026-12-12/p6-sidebar-after-light.png) |
| ![Before, dark](images/ade-redesign-2026-12-12/p6-sidebar-before-dark.png) | ![After, dark](images/ade-redesign-2026-12-12/p6-sidebar-after-dark.png) |

- **Glyph first.** One glyph in an 18-unit column at the row's left; titles start at one place. The most important
  state wins: waiting on you › failed › working › checks failing › ready to merge › the pull request's state ›
  unread › done › idle.

  | State | Glyph |
  |---|---|
  | Waiting on you | `!` in an amber dot |
  | Failed | `×` in a red dot |
  | Working | open ring, accent |
  | Checks failing | pull request icon, red `×` badge |
  | Ready to merge | pull request (or branch) icon, violet check badge |
  | Pull request | its icon in GitHub's state colour |
  | Unread | blue dot (the title is bold too) |
  | Done | muted check |
  | Idle | hollow muted dot |

- **Title** on up to two lines, then "…".
- **Meta line by state**: working, `branch · +N −M · 0:41` (one shared tick, only working rows redrawn); with a pull
  request, `PR #12 · checks passing`; otherwise `branch · age`. A Needs you row starts with its project. The agent's
  name ends the line only while the listed rows use more than one agent.
- **Row actions** over the row's end: Pin, Rename, Archive and "…", icon buttons shown under the pointer and on the
  keyboard's row (focus visible). The context menu and every key stay; Backspace archives nothing (W10).
- **Top**: an Active/Archived segmented control, then the filter, hide done and New session.
- **Project dots**: each project or folder heading has a colour dot, one of six theme tokens picked from its path's
  hash, stable across lists and runs.
- **Pinned** rows sort first in their group and keep a small pin at their end; the pin is in the catalog.

![Keyboard focus shows the row's actions](images/ade-redesign-2026-12-12/p6-sidebar-actions-dark.png)

## Visual system

Since 2026-12-12 (P1 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md)). The ADE's rules are in
`src/main/resources/com/editora/styles/ade.css`, apart from `app.css`. The ADE scene loads both, `app.css` first
(`AdeChrome.sheets()`), and so does every dialog (`Dialogs.styled`). `AdeCssTest` and `AdeVisualSystemFxTest` pin what
follows.

![The ADE window in the visual system, light](images/ade-redesign-2026-12-12/p1-window-after-light.png)

**Tokens.** `ade.css` uses the theme's AtlantaFX `-color-*` colours and the state tokens of `app.css` (`-state-*`,
and `-state-key` for keys). It has no fixed colour, so Editora Light and Dark, Primer, High contrast and the other
bundled themes all draw the ADE. Two names on `.root` in `app.css` give the surfaces a meaning:

| Token | Is | Carries |
|---|---|---|
| `-ade-frame` | `-color-bg-subtle` (Porcelain #F4F5F9 in Editora Light) | the header, the sessions sidebar, the pane stripe, the status bar, the gutters between columns, and cards on the paper (the prompt bubble, the task list, a turn footer's file chips, a Diff hunk) |
| `-ade-paper` | `-color-bg-default` (white in Editora Light, Ink #1B1E2A in Editora Dark) | the transcript, the composer, the side pane |

The accent (Caret teal) marks the one main action of a region and live work. Periwinkle (`-state-key`) is for keys
(a chord chip) and, since P8, for a review comment under its line in review mode.

**One surface per region.** Regions are parted by tone, never by a border line. A list or tree inside a region draws
no border and no ground of its own: the sessions list is the sidebar, the Diff pane's list is the pane. Two papers side
by side (the transcript and the side pane, the two sides of a split) are parted by a 4 px gutter of the frame, with no
grip drawn on it; it takes the accent's tint while it is dragged. A selection is the selection tint (`-state-sel`),
and the keyboard's place keeps its focus ring.

**Spacing.** Paddings and gaps are on a 4/8 px grid; 2 px is the half step of a dense row.

**Type.** Four sizes: 12 px for meta (a row's second line, counts, the status bar), 13.5 px for the UI (the window's
own size, on `.ade-window`), 14.5 px for the transcript's body (prompts and replies), 15 px for titles (the window's,
a column's, an empty state's). They are pixels in `ade.css`, and `UiZoom` scales every length of the sheet, so they
follow the UI zoom. A glyph mark sized by its row's text (the row's dot) keeps an em size.

**Radii.** 8 px. A key cap (the Go to Session digit, a chord chip) has 4 px, and so has the prompt bubble's corner at its bottom end; a pill (the waiting count, "↓ Latest")
is fully round.

**Icon buttons.** A toolbar action with an obvious glyph is an icon button (`AdeChrome.ICON_BUTTON`): the sidebar's
New session is an accent **+**, the header's Show IDE window the IDE window glyph, the session header's overflow a
**⋯**. Its tooltip and accessible name say
its words and chord (TBAR-01, TBAR-03), set again on a keymap change; New session stays in the Tab order, Show IDE
window is reached by its command, menu row and the palette (KBD-15).

**Empty states.** A calm column centred on the paper, at most 520 px wide: a title, one muted sentence, one main
button in the accent with its chord beside it as a chip, then the quieter extras (recent projects, the agents found,
the first launch's keymap question).

## Turns

Since 2026-12-13 (P2 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), "Turns, not logs"). Each turn
of the transcript reads as three parts and a footer, in a reading column at most 720 px wide (`AdeTranscript.
COLUMN_WIDTH`, scaled by `UiZoom`; Settings' "Reading width" changes it since P12, see
[Density and reading width](#density-and-reading-width)), centred on the paper. [ade-transcript.md](ade-transcript.md#turns) has the
behaviour; `AdeTurnsFxTest` pins it.

![A finished turn, folded, light](images/ade-redesign-2026-12-12/p2-done-after-light.png)

**The prompt** is a quiet bubble at the column's end: the frame tone, no border, the 8 px radius with a 4 px corner at
the bottom end (the one exception to the radii above), at most 80 % of the column. Its hover row is under it.

**The work** is one muted 12 px line under the prompt: a chevron, the words, and a hairline rule to the column's
end. Running, it is the ticker under the transcript: the accent spinner, what the agent does now, the turn's clock and
its steps ("Editing README.md · 0:07 · 3 steps"). Finished, "Worked 41 s · read 3 files · ran `mvn test` · edited 1
file", a command in the monospace face. A failed call turns the line's words the danger colour, with ✗ before them.
Open, the tool cards, thoughts and subagent cards show under it as before.

**The answer** is the reply's prose at 14.5 px in the column; a code block takes the column's width.

**The footer** is one row: a chip per changed file (frame tone, 8 px radius, its name and +N −M), Review and Undo as
small buttons, the time in meta type, and a quiet Copy icon. The latest turn's footer has the recap over the row when
there is something to say (a failure, the tasks, how a plan was answered, the agent's question and buttons).

## Density and reading width

Since 2026-12-13 (P12 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), "Density and reading width").
Two choices under Settings → AI → ADE, kept in `settings.json` (schema 222, additive, after P11's 221): `adeDensity` and
`adeReadingWidth`. `AdeDensityFxTest`, `AdeReadingWidthFxTest` and `AdeDensitySettingTest` pin them.

![The same session in Comfortable, light](images/ade-redesign-2026-12-12/p12-comfortable-light.png)

![The same session in Compact, light](images/ade-redesign-2026-12-12/p12-compact-light.png)

**Density.** Comfortable (the default, the spacing above) or Compact. Compact is one style class, `ade-compact`, on the
window's root (`AdeController.applyDensity`); its rules are the `/* P12 density */` block at the end of `ade.css`, so
no node's code knows the density. Compact halves the vertical padding of the sidebar's rows, the transcript's entries,
the prompt's bubble, the footer, the ticker, the window's header, the session header (its minimum height 44 → 36 px),
the composer and its card, the side pane's rail and the status bar. Indents, widths, type sizes and radii stay; the
grid stays 4/8 px. View ▸ Toggle Compact Density (`ade.toggleDensity`, also in the palette) flips it and saves it;
every ADE window follows. Where code sets a padding (`UiZoom.padding`), the block also states the Comfortable value,
because a CSS rule that stops matching returns a property to its initial value, not to the code's.

**Reading width.** Narrow (600 px), Normal (720 px, the default, P2's column), Wide (960 px) or Full (the
transcript's width). `Settings.adeReadingColumn` gives the width; `AdeTranscript.setReadingWidth` sets it on every
entry built and on the ticker, and an entry built later takes it. The width is logical: it follows the UI zoom
(`UiZoom.follow`), so Normal at 125 % is 900 px and Wide 1,200 px. The prompt's bubble keeps its 80 % of the same
column; the work line and the footer keep to it. The answer's text takes the whole column: the Markdown renderer's own
860 px cap (the IDE panel's) is lifted in the transcript, so Wide and Full widen the prose, not only its row.

![Wide at 125 % zoom, light](images/ade-redesign-2026-12-12/p12-wide-125-light.png)

**Code blocks and tool output stay in the column.** No setting lets them run wider: a wide block scrolls inside the
column, and Full is the choice for whoever wants long lines. One rule for everything in a turn keeps the column's
edge straight.

**Zoom keys.** In the ADE the keymap's text zoom keys (Ctrl+= / Ctrl+- / Ctrl+0 in CUA, each keymap's own elsewhere)
run `view.uiZoomIn` / `Out` / `Reset`, shown on those rows of the View menu and the palette. The IDE window keeps
them for its editor text. The UI zoom is one setting for the app (`UiZoom` scales every window's sheets), so zooming
in the ADE zooms the IDE's chrome too; a zoom of the ADE alone would need a per-window `UiZoom`, which it does not have.

**One ring.** The composer's context ring is `AdeUsageRing.context()`, the class the session header's plan usage ring
is: a fixed 18 px face (track and arc, unmanaged, so a new share redraws and lays nothing out), a tone class swapped
for the old one (`plan-warn` / `plan-danger`, `context-warn` / `context-danger`), and its words as tooltip and
accessible text. The composer's nested `ContextRing` is gone; so is its tooltip that kept the words of its first hover.

**Cost.** A density change restyles the window once; nothing runs per event. Measured with `AdeDensityProbeTest`
(opt-in), 2026-12-13, Linux, headless, 900×700, a 5,000-entry chat, the shared build machine under load; medians of 7
rounds after 3 warm-up rounds, the two densities alternating round by round:

Two runs of each branch, interleaved (this branch, base, this branch, base); each cell is run 1 / run 2. Before is the branch's base (`ef08ad82f`), where `ade-compact` matches no rule, so its two rows are the same window measured twice: their spread is the noise.

| Stream 1,000 reply chunks into a 5,000-entry chat | Before | Before, class set (no rules) | After, Comfortable | After, Compact |
|---|---|---|---|---|
| Wall time | 1,663 / 1,682 ms | 1,650 / 1,643 ms | 1,632 / 1,664 ms | 1,632 / 1,684 ms |
| FX-thread CPU | 317 / 341 ms | 258 / 340 ms | 206 / 284 ms | 197 / 331 ms |
| FX-thread allocation | 245 / 243 MB | 245 / 246 MB | 245 / 245 MB | 245 / 246 MB |
| Layout time in pulses (sum / longest) | 154 / 21, 168 / 25 ms | 142 / 20, 148 / 14 ms | 120 / 12, 159 / 18 ms | 115 / 10, 164 / 25 ms |

| Scroll 200 steps of 120 px from the start | Before | Before, class set (no rules) | After, Comfortable | After, Compact |
|---|---|---|---|---|
| Wall time | 3,199 / 3,196 ms | 3,195 / 3,198 ms | 3,199 / 3,198 ms | 3,195 / 3,198 ms |
| FX-thread CPU | 34 / 44 ms | 34 / 44 ms | 29 / 44 ms | 29 / 40 ms |
| FX-thread allocation | 2 / 2 MB | 2 / 2 MB | 2 / 2 MB | 2 / 2 MB |
| Layout time in pulses (sum / longest) | 22 / 1, 28 / 1 ms | 21 / 0, 28 / 0 ms | 19 / 0, 31 / 0 ms | 16 / 0, 27 / 0 ms |

No row is worse than before. Wall time is bound by the pulses the probe waits for. Compact against Comfortable moves −4 % and +17 % in the stream's CPU across the two runs; the base's two identical rows moved −19 % and 0 %, so that is the machine's noise (the shared build machine had other builds running). Allocation, the steadiest figure, is the same everywhere: a density is a restyle, nothing per event.


## The side pane and its rail

Since 2026-12-13 (P7 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), decision D3). The full
behaviour is in [ade-side-panes.md](ade-side-panes.md#the-rail-and-each-sessions-pane-p7).

![The rail's badges with the side pane closed, light](images/ade-redesign-2026-12-12/p7-rail-closed-light.png)

- **Closed by default.** A new window and a new session show no pane: the transcript has the width. The pane opens
  on a rail button, its chord or its menu row, and never by itself, not on a file change or any other agent activity
  (D3); the rail's badge says there is something to see.
- **The rail.** The stripe of pane buttons on the frame. A button's badge says what its closed pane
  has for the session shown: a count in an accent pill (Diff, the files to review), a count in an amber pill, red
  with an error (Problems), done/total in a quiet pill (Plan), a green dot (Run, while the agent runs a command or the
  tests run) or a dot coloured by the pull request's checks (PR: green passing, amber pending, red failing, the
  accent with none). The badge's words are in the button's tooltip and accessible name, after the pane's name and
  chord (ACC-05: never colour alone). A badge changes in place, with no motion; P11 owns motion.
  A dot or one digit sits at the icon's top right; a wider pill ("2/4", "12", "↑2") would cover the icon, so the
  icon moves up and the pill goes under it, in the same button. The rail is 44 px wide, room for "10/12" at 12 px.
- **One pane per session.** Each session keeps its pane open or closed, which pane, and its width; switching sessions
  restores them. `ade-state.json` keeps them (`sessionPanes`, schema 6).
- **Narrow windows.** Below 1,100 px of window width the pane lies over the transcript from the right, with a shadow on
  its edge and no scrim; the transcript keeps its width. Esc in the pane, or a click outside it, closes it. At 1,100 px
  or more it docks beside the transcript in the split, as before.

![The side pane over the transcript in a narrow window, dark](images/ade-redesign-2026-12-12/p7-narrow-overlay-dark.png)

- **Empty panes offer the next action.** Diff says "No changes yet."; the Run pane with no run offers **Run Tests**
  and, when the project has a run configuration the ADE starts, **Run App**; the PR pane offers **Open PR…** once the
  branch has commits; Preview focuses its address field and offers the running apps' addresses; Problems says "No
  problems in the files this session changed"; Terminal opens a shell; Files lists the folder.

## Decision dock

Since 2026-12-13 (P3 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md)). A permission request, an
agent's question and a plan waiting for approval do not show as cards in the transcript. They dock on top of the
composer until answered: an amber surface with rounded top corners, joined to the composer's card (since P4; the field before), whose top corners
go square while something is docked (`AdeDecisionDock`, held by `AdeComposer`'s dock slot). `AdeDecisionDockFxTest`
pins what follows.

![A command waiting for permission in the decision dock, light](images/ade-redesign-2026-12-12/p3-dock-after-light.png)

**One row.** The question ("Allow `mvn test`?") and a muted second line that says who asks when it is not the session's
own agent (a side session: Subagent “Check the tests”) and "1 of 3 waiting" when more than one waits. Then **Allow
once** (the accent, marked ⏎), **Allow…** (a menu with the other answers the card offered: Allow for this session,
Always allow in this project, the agent's own; what a remembered answer covers is its tooltip), **Reject**, and the
Allow chord as a chip. A command longer than a line, and a change the agent would make, show whole under the row.

**Keys.** Enter in the empty composer allows once. Text typed in the composer while the dock is up is the reason for a
reject: Enter (or Send) rejects once and sends the text to the agent as the next prompt; the composer's placeholder
says so. Ctrl+Alt+Y and Ctrl+Alt+X answer the docked request from any window. On the row, ← and → move between its
buttons, Enter presses the focused one, Esc rejects, and ↑ and ↓ step between waiting requests (the dock's small
arrows too). The 700 ms grace period stays: an answer pressed sooner is not taken. A waiting request never takes the
focus; it is the sidebar's Needs you, as before.

**Several waiting.** The dock shows the oldest first; answering one shows the next.

**Questions.** The question form is compact in the dock: options as compact rows, multi-select and the free text
answer as before, Answer and Decline in the row. Enter in the empty composer moves the keyboard to the first option. A
long form makes the dock grow to at most 40 % of the transcript's height and scroll inside. Text sent from the
composer declines the question and goes to the agent as the reply.

**Plans.** The plan stays in the transcript as the amber plan card, to be read where it was written; its actions
(Implement, Approve only, Reject with its comment, Open plan, More) wait in the dock.

**The transcript's line.** Where the request was asked, the transcript keeps one line: "! Waiting: Allow `mvn test`"
while it waits, then "✓ Allowed `mvn test` once · 14:02", "✗ Rejected `mvn test`: use Gradle", "✓ Answered: Color:
Blue", "· Not answered: …" when the turn ended first. A plan's card says how it was answered.

**The IDE.** The AI Agent panel keeps its inline cards, unchanged: the dock is the ADE's presentation of the same
`AgentPermissionCard` and `AgentQuestionForm` (`forDock`, `compact`), and an answer in either view settles the other.

## Jump

Since 2026-12-13 (P10 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md)). **Ctrl+K** (⌘K) opens the
window's Command Palette to jump: one 620 px card, one list, the sessions, projects, commands and the words of every
session's transcript ranked together as you type. The details and the numbers are in
[ade-sessions.md](ade-sessions.md#jump-to-ctrlk); `AdeJumpFxTest` and `CommandPaletteJumpFxTest` pin what follows.

![Jump To… listing sessions, projects and commands, light](images/ade-redesign-2026-12-12/p10-jump-light.png)

**Rows.** The palette's 36 px row, one line each. A quiet tag names the kind (Session, Project, Transcript), then the
title with the typed characters in the accent, then the detail muted: a session's project and branch, a project's
"New session in ~/src/editora", a transcript place's snippet with the words found in the accent. An archived session
ends with an "Archived" pill. A command row is the palette's own: title and chord.

![Words found in another session's transcript, dark](images/ade-redesign-2026-12-12/p10-text-dark.png)

**Order.** With no query the active sessions newest first, the archived ones, the projects, then the commands. With a
query everything is ranked together, a session whose title holds the words first; the transcript places stream in
under the rest from three characters on, while "Searching session transcripts…" says the empty list is not final.

**Sigils.** `>` commands, `#` sessions, `@` projects, `"` transcript text: the legend under the list names them. The
palette's own chord still opens the palette on the commands alone, its query empty (PAL-04).

**Choosing.** A session shows; a project opens New session on it; a place shows its session scrolled to the message,
the find bar open on its words and the message marked.

## Composer

Since 2026-12-13 (P4 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md)). The composer is one rounded
card (`AdeComposer`): what is attached, the field, and a bar of chips, all inside it. `AdeComposerCardFxTest` pins what
follows.

![The composer card while a turn runs: one queued prompt over the card, a second one typed, and the round button reading Queue](images/ade-redesign-2026-12-12/p4-queue-after-light.png)

Before and after, light and dark: idle
([before](images/ade-redesign-2026-12-12/p4-idle-before-light.png),
[after](images/ade-redesign-2026-12-12/p4-idle-after-light.png)), working with a queue
([before](images/ade-redesign-2026-12-12/p4-queue-before-light.png),
[after](images/ade-redesign-2026-12-12/p4-queue-after-light.png)), and with the dock up
([before](images/ade-redesign-2026-12-12/p4-docked-before-light.png),
[after](images/ade-redesign-2026-12-12/p4-docked-after-light.png)); the `-dark` files beside them. They come from
`scripts/screenshots/docs11/ade-composer.txt`.

**The card.** On the paper with a hairline ring (`-color-border-default`) and a 12 px radius, the one surface of the ADE
rounder than 8 px (`AdeCssTest` allows it there alone). The field inside is borderless; while it has the focus the card's
ring takes the focus colour, so there is one ring (ICON-12). While the decision dock is up (P3) the card's top corners
go square and the dock's, 12 px, join it. The rules are under `/* ---- P4 composer` at the end of `ade.css`.

**In the card, from the top.** The attached files as chips (`AgentPromptAssist.mentionChips`, quiet pills on the
frame's tone); the field, whose placeholder is "Ask the agent, or type @ for a file…" (the dock's own placeholder while
one waits), with Enter, Shift+Enter, `@`, `/` and Esc in its tooltip; then the bar:

| Part | Is |
|---|---|
| **+** | An icon button; its menu has Attach files… (the file chooser `AgentPromptAssist.chooseFiles` opened before), Attach image… (the same, images only) and Mention a file (types `@` at the caret, after a space when a word ends there, so the `@` list opens) |
| Place | `AdePlaceChip`, before the first prompt only (G18) |
| Agent | A chip that names the agent. Not a picker: a session keeps its agent. Its tooltip says so |
| Model, mode, effort | `AdeChoiceChip`: pills on the frame's tone, no dropdown-button chrome, a small caret, the menu opening upward. The effort chip says what it is ("Effort: High") and shows only while the agent offers levels (its ACP `thought_level` option) |
| Context ring | `AdeUsageRing.context()` (the header's ring class since P12), 18 px: an arc filled clockwise by the share in use; the accent, amber (`context-warn`) from 80 %, red (`context-danger`) from 95 %. Its tooltip and accessible text say the share, the tokens and the session's cost. A fixed size: a new share redraws the arc and lays nothing out. A click (or `ade.contextUsage`) opens the context popover over it (`AdeContextPopover`): the paper with a hairline ring and a card's shadow, a stacked bar on the free space's track, a row per part (the agent's setup grey, what the user brought violet, the conversation the accent) |
| The round button | One button in the accent (`AdeComposer.Action`): **Send** (↑) while no turn runs; **Stop** (■) while one runs and nothing is written or attached; **Queue** (↑ with a small stack) once something is. Queue queues, or sends into the turn where the G4 setting says so (then it reads Send). Its words are its text, shown only as its name: its tooltip and accessible text carry them and the key (Enter, or Esc for Stop, TBAR-01). A Stop that waits for the agent to start shows Stopping… and is disabled |

When the bar is short (a side pane, a split view side) the agent's chip goes first; nothing on the bar is cut short.

**No typing cost.** The round button follows the field through one text listener that compares only "is anything
written" and changes the button when that flips (Stop ↔ Queue); it keeps one size in every state, so a key never lays
out the bar again (`typingLaysTheBarOutOnlyWhenTheButtonFlips`).

**Over the card.** The queued prompts as compact rows on the frame's tone: the prompt cut to one line (all of it in the
tooltip), then Send now · Edit · Remove (and Send during turn in a Claude Code session) as quiet text buttons; "Queue
paused" over them while Stop or a failed turn holds them. The plan limit line (⚠, amber or red) stays over the card.

**Not done here.** The `@` list keeps its look; the IDE panel's composer (D5) takes this card later (the start
screen's took it in P5, below). The context ring and the header's usage ring (P9) are one class since P12 (`AdeUsageRing`, below).

## Start screen

Since 2026-12-13 (P5 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md); behaviour in
[ade-sessions.md](ade-sessions.md), "New session"). The middle column with no session is `AdeStartScreen`, which took
the place of the empty state's New session button and of the dialog as the first step. `AdeStartScreenFxTest` pins it.

![The start screen over an open session: the back link, the title, the composer card with project, base, worktree and agent chips, then Needs you and Recent sessions](images/ade-redesign-2026-12-12/p5-over-after-light.png)

Before and after, light and dark: first launch
([before](images/ade-redesign-2026-12-12/p5-first-before-light.png),
[after](images/ade-redesign-2026-12-12/p5-first-after-light.png)), with recent sessions and none open
([before](images/ade-redesign-2026-12-12/p5-recent-before-light.png),
[after](images/ade-redesign-2026-12-12/p5-recent-after-light.png)), and New Session over an open session (before: the
dialog, [before](images/ade-redesign-2026-12-12/p5-over-before-light.png),
[after](images/ade-redesign-2026-12-12/p5-over-after-light.png)); the `-dark` files beside them. They come from
`scripts/screenshots/docs11/ade-start.txt` (the "before" from the same steps on the base, the dialog by `winshot`).

**From the top**, in one 640 px column centred in a scroll pane: the back link ("← Back to “title”", only over a
session); the title "What should the agent do?" at 15 px bold (the title size of the type scale; the mock's 17 px is off it); the composer card, P4's `ade-composer-card` with the
field at 14.5 px and four rows tall, and its bar: the chips (`ade-composer-chip` pills, menus opening downward) in a
wrapping row, the round Send (P4's `ade-composer-send`, ↑) at the right. The worktree toggle is a pill in the accent's
subtle tone while on ("New worktree"), quiet while off ("In the folder"). A risky mode chip carries ⚠ and the amber of
`ade-composer-chip-warn`. Under the card, one line: **Start from an issue…** (a quiet text button) at the left, **More
options…** (a link) at the right; the folder-gone error under that. Then the sections, each with a small bold title:
Needs you, Recent sessions; each card is a flat button with the state glyph (the accent while working, amber for needs
you, red for failed), the title, and a muted line "project · state · age". Then the first run's pieces as they were:
Turn on AI, the recent projects, the agents found, the keymap question.

**One main action.** Send is the accent; while AI is off Turn on AI is the one accent button and Send is disabled. The
rules are under `/* P5 start screen` at the end of `ade.css`.

## Motion

Since 2026-12-13 (P11 of [the redesign proposals](ade-redesign-proposals-2026-12-12.md), "Liveness you can feel"). The
window shows that the agent works with one calm pulse, never with movement: nothing slides or jumps, and a change in the
background is said once. `AdeMotion` is where every animation of the window starts; `AdeLivenessFxTest` pins what
follows, and `AdeLivenessCostProbeTest` measures what it costs.

![A session at work: its row's ring and the header's state pill at the dim end of the pulse, light](images/ade-redesign-2026-12-12/p11-working-light.png)

**One clock per window.** `AdeMotion.Clock` is a single `Timeline` at 12.5 frames a second (`AdeMotion.FRAME`, 80 ms),
owned by `AdeSessions` and shared by everything that moves while the agent works. Its clients are the sessions list
(one client for every working row, however many: the list writes the pulse to the cells it has, so the clock holds no
node), each session header's state pill, and the rows that flash. It runs only while it has a client, the window it
follows can be seen (showing, not iconified) and motion is not reduced; otherwise it stops by itself, and the
transcript's own once-a-second clocks are untouched.

| What | How | Length |
|---|---|---|
| A working row's ring, the header's state glyph | opacity between 1 and 0.35, one beat for all (`AdeMotion.pulseLevel`) | a beat of 2.4 s, while it works |
| A background session that finished | its row tinted with the accent (`-state-accent-bg`), behind the row's words, once | 0.15 s up, 0.45 s held, 0.9 s down |
| … that failed, or began waiting on you | the same, in red (`-state-red-bg`) or amber (`-state-amber-bg`) | the same |
| A new transcript entry at the end (a prompt, a reply, the work line, the footer) | fades in (`AdeMotion.appear`) | 140 ms |
| The decision dock | fades in and rises 6 px | 140 ms |

**Calm, not noisy.** Only the glyph pulses, never the words beside it; a flash changes no layout (it is the opacity of
a tint under the row) and never scrolls the list to the row; the session the window shows (either side of the split
view) does not flash, since its change is in front of the user. An entry fades in only while the transcript follows
its end: once the user scrolls up to read, what arrives below neither moves the view nor fades in when they come back
to it. Opacity and translation lay nothing out.

![A background session's row flashing as its turn finishes, dark](images/ade-redesign-2026-12-12/p11-flash-done-dark.png)

**Reduced motion.** **Settings → AI Agent → ADE sessions → Reduce motion in the ADE** (`adeReduceMotion`, off) turns
every animation above into its end state at once, and so does the system's reduced-motion setting
(`Platform.getPreferences().isReducedMotion()`, read by `Motion`) while it is off. Turned on mid-animation, the pulse
stops at full opacity, a flash ends and a fade shows its node in place. The transcript's ticker then shows a still
ring for its spinner (ACC-04, Pauta 6.2.0). Not yet covered: the rail's busy badge and the IDE's own spinners, which
are the IDE's `RunPanel.busySpinner`.

**Streaming.** Measured for P11 on P2's path: as a reply streams in 7-character chunks across a bold run, a list and a
code block, it never gets shorter between frames once its first render landed; that first render may settle the first
line by 1 px, while the reply is fading in (`AdeLivenessFxTest.aStreamedReplyNeverShrinksAsItGrows`). Nothing was
changed there.

**Cost.** The pulse adds frames only where nothing else moved: with the shown session working, the ticker's spinner
already draws every frame. `AdeLivenessCostProbeTest` (opt-in, `-Dade.liveness.probe=true`), median of three runs on
the headless test platform, per 10 s of an idle window:

| Window | FX CPU before → after | Frames with a change | FX allocation |
|---|---|---|---|
| 1 session working, shown | 1,232 → 1,205 ms | 624 → 624 | 2.0 → 1.8 MB |
| 10 working, one shown | 1,142 → 1,347 ms | 623 → 624 | 5.4 → 5.4 MB |
| 10 working in the background, an idle one shown | 151 → 373 ms | 11 → 127 | 4.9 → 4.9 MB |
| the same, reduced motion | 151 → 149 ms | 11 → 11 | 4.9 → 5.1 MB |

The background case is the pulse itself, about 12.5 frames a second; the clock started at 20 a second and was lowered
to 12.5 for it (185 frames and 390 ms in one run at 20). The runs vary by about 20 % on a shared machine. Hidden, minimised or with nothing working, the clock does not run.

## Reusing the IDE agent cells

These cells are reused as they are: user turn, agent message, `AgentStepGroup`, `AgentToolCard`,
`AgentThoughtBlock`, `AgentDiffView` rows, `AgentTurnSummary`, and the composer pickers. Each takes plain data
and callbacks.

Things that must change before the ADE can host them:

1. **CSS scope.** Every agent rule is `.agent-panel .X` (`app.css` about lines 5930–6263). The ADE transcript
   root gets the `agent-panel` style class too. That is the smallest change, and rules stay in one place.
2. **Statics.** These are read from other classes and must become per-session values passed in:
   - `AgentPermissionCard` reads `AgentCoordinator.PERMISSION_GRACE_NANOS`.
   - `AgentSessionsSidebar` reads `AgentCoordinator.displayLabel`.
   - `AgentPanel` reads `AgentCoordinator.compactCount`.
   - `AgentThoughtBlock` reads `AgentPanel.MAX_ENTRY_CHARS`.
3. **`AgentActivity`** is a static map keyed by project root, so two sessions on one folder overwrite each
   other's state. Key it by session id.
4. **Transcript component.** `toolCall`, `askPermission`, `appendTurnSummary`, `appendUserPrompt`,
   `appendError` and `messageEntry` live only in `AgentPanel`. Move them into one `Transcript` that both the
   IDE panel and the ADE build.

Cells that change:

| Cell | Change |
|---|---|
| `AgentPermissionCard` | The buttons have fixed labels by option kind (Allow once / Always for this session / Deny). The agent's own `option.name()` becomes the tooltip. Each button shows a chord chip from the keymap. A new outcome says where the request was answered ("Allowed in the IDE window"). The card is amber until it is answered. |
| Plan entries (☐ ◐ ☑) | They become a card with "N of M", a progress bar and a collapse toggle. It is pinned while working and folds to one line when done. |
| `AgentSessionsSidebar` | Rows are grouped by project folder. Each row leads with one state glyph, then a title on up to two lines and a meta line by state (see "The sidebar's rows"), bold when unread, with Pin, Rename, Archive and "…" on hover or keyboard focus. Archive replaces Delete (Undo in the echo area, CONF-07). It also gets a filter box (FIND-03). |
| Wrap-up card (new) | A recap of two or three sentences, pills for what was verified (green only for a check that passed), and at most one question with one or two buttons. The first button is the default. |
| Diff hunk header (new) | A hunk header with Keep and Undo, plus a Kept fold. The diff pane uses it, and the IDE's agent diff can too. |

## Keyboard

The checks used all 9 keymaps in `src/main/resources/com/editora/keymaps`. Modifiers were normalised before
comparing, and multi-chord prefixes count as taken. `KeyDispatcher` tells AltGr apart from Ctrl+Alt, so
Ctrl+Alt chords are safe on Windows layouts that type with AltGr. On macOS, Ctrl+Alt becomes ⌘⌥ (`M-Cmd-…`).

### New chords

| Command | CUA, IntelliJ, VS Code, Sublime | macOS | Emacs | Action |
|---|---|---|---|---|
| `window.openAde` (IDE) / `ade.showIde` (ADE) | Ctrl+Alt+A | ⌘⌥A | `C-x 5 a` | Flip between the two windows |
| `tool.adeDiff` … `tool.adePreview` | Ctrl+Alt+1 … 8 | ⌘⌥1 … 8 | `C-M-1` … `C-M-8` | A side pane, in the stripe's order: Diff, Plan, Terminal, Files, Run/Test, Problems, PR, Preview (TABS-13). Shows it; focuses it when it shows but the focus is elsewhere; hides it from inside it (ADE UI/UX review 2026-12-11, W20/W21). `tool.adeTasks` has no key: it shows the Plan pane, which holds the earlier task lists (W19) |
| (in the Preview pane's page) | Shift+Esc | ⇧Esc | Shift+Esc | Leave the page for its address: every other key goes to the page, as in a terminal (KBD-15) |
| `ade.openInIde` | — | — | — | Open the focused line or hunk in the IDE. Designed as Ctrl+Alt+I, ⌘⌥I, `C-x 5 i`; no keymap has it yet |
| `ade.nextWaiting` | Ctrl+Alt+W | ⌘⌥W | `C-M-w` | Go to the next session waiting on you |
| `agent.permission.allow` | Ctrl+Alt+Y | ⌘⌥Y | `C-M-y` | Allow once (in the IDE too) |
| `agent.permission.allowAlways` | Ctrl+Alt+Shift+Y | ⌘⌥⇧Y | `C-M-S-y` | Always for this session |
| `agent.permission.reject` | Ctrl+Alt+X | ⌘⌥X | `C-M-x` | Deny |
| `ade.wrapUp.primary` | — | — | — | The wrap-up card's first button. Designed as Ctrl+Alt+G, ⌘⌥G, `C-M-g`; no keymap has it yet |
| `ade.toggleUnread` | Ctrl+Alt+U | ⌘⌥U | `C-M-u` | Mark read / unread |
| `ade.togglePin` | Ctrl+Alt+Shift+P | ⌘⌥⇧P | `C-M-S-p` | Pin / unpin |
| `ade.toggleSplit` | Ctrl+Alt+\\ | ⌘⌥\\ | `C-M-\` | Open or close the split view |
| `ade.archiveSession` | Ctrl+Alt+Shift+A | ⌘⌥⇧A | `C-M-S-a` | Archive (undoable) |
| `ade.jump` | Ctrl+K (CUA only; IntelliJ, VS Code and Sublime: their Search Everywhere key, Ctrl+Shift+E) | ⌘K (CUA only; the others ⌘⇧E) | `M-S-x` (Search Everywhere) | Jump To…: sessions, projects, commands and transcript text (P10). Ctrl+K is IntelliJ's Commit, Emacs' kill-line and the VS Code and Sublime chord prefix, so those keymaps keep it; in the ADE every keymap's `search.everywhere` key opens Jump To… (`KEY_ALIASES`) |

Emacs differs in two rows because `C-M-a` is `nav.beginningOfDefun` and `C-M-i` is `edit.completion` there.
`C-x 5` is the Emacs prefix for frames, next to `C-x 5 2` (`window.new`). The Emacs keymap needs no M-1…M-0
pane chords, because the IDE panels already use them (TABS-13 allows that).

### Existing chords the ADE reuses

| Command | Chord (CUA) | In the ADE |
|---|---|---|
| `agent.newSession` | Ctrl+Shift+N or Ctrl+Shift+U (IntelliJ Ctrl+Alt+J or Ctrl+Shift+U; macOS ⇧⌘U) | New session dialog. The plan's Ctrl+N is dropped: it is `file.new` (CUA), Go to Symbol (IntelliJ) and `nav.lineDown` (Emacs). On Linux, GTK's input method takes Ctrl+Shift+U in a text field (the composer) for Unicode entry, so the non-Mac keymaps add Ctrl+Shift+N (IntelliJ: Ctrl+Alt+J, as Ctrl+Shift+N is its Go to File), listed first so menus show it (Linux re-check 2026-12-10, N4). |
| `agent.focusChat` | Ctrl+Shift+J | Focus the composer |
| `agent.toggleChats` | Ctrl+Shift+. | Show or hide the sessions sidebar |
| `agent.previousChat` / `agent.nextChat` | Ctrl+Shift+[ / ] (Sublime Ctrl+Alt+Shift+[ / ]) | Previous / next session |
| `window.other` / `window.otherReverse` | Alt+PgDn / Alt+PgUp (Emacs `C-x o` / `C-x O`) | Next / previous region, split sides included (ACC-06) |
| `palette.show` | Ctrl+Shift+P (IntelliJ Ctrl+Shift+A, Emacs `M-x`) | Command Palette (PAL-01), commands only; Ctrl+K does not replace it |
| `search.everywhere` | Ctrl+Shift+E (macOS ⌘⇧E, Emacs `M-S-x`) | Jump To… (`ade.jump`), the ADE's search of everything |
| `tool.terminal`, `tool.problems` | Ctrl+\` and the keymap's own | The ADE's Terminal and Problems panes |
| `view.settings`, `find.show`, `app.quit`, `edit.cancel` | as bound | Settings, find bar, Quit, cancel |

These commands exist with no default chord. The ADE gives none to `diff.nextChange` / `diff.previousChange`
(the diff pane has fixed keys, below), `agent.stop` (Esc in the composer), or `agent.selectClient` /
`selectModel` (slash commands, below). `agent.selectMode` has `Ctrl+Alt+.` (`⌘⌥.`) and the ADE's `ade.cycleMode`
(next mode, Claude Code's Shift+Tab) `Ctrl+Alt+Shift+M` (`⌘⌥⇧M`): Shift+Tab itself is focus traversal. The composer's
mode and model chips are in [ade-sessions.md](ade-sessions.md#mode-and-model).

### Fixed keys inside a focused list or pane

These keys are not chords, so the pane may print them as hints (KBD-13).

- **Sessions list:** Enter opens, F2 renames, Delete archives (Undo in the echo area), Shift+F10 or the Menu key
  opens the row menu (MENU-09), and typing goes to the filter box.
- **Diff pane:** K keeps the hunk, U undoes it, Alt+↓ / Alt+↑ move to the next / previous hunk, Enter opens the
  line in the IDE.
- **Composer:** Enter sends, Shift+Enter adds a new line, Esc stops, ↑ / ↓ walk the prompt history, @ adds
  context, Ctrl+V pastes attachments. The field's tooltip lists them; its placeholder no longer does (P4). `/model`, `/mode` and `/agent` open those pickers.
- **New session dialog:** Enter starts, Esc cancels, Space flips the worktree switch (KBD-18).
- **Empty state:** 1–9 open a recent project (WELC-08).
- **Everywhere:** Ctrl+F opens the find bar over a transcript, terminal or viewer (FIND-01). Ctrl+= / Ctrl+- /
  Ctrl+0 (the keymap's text zoom keys) zoom the window: in the ADE they run the UI zoom's commands (`KEY_ALIASES`,
  P12), as the ADE has no editor text to zoom.

## Pauta 6.2.0 rules the window must meet

The rule texts are in `src/test/resources/pauta-rules.json`. These rules shape this window. The usual rules
for every Editora change still hold too.

- **Same on every OS:** OS-01, OS-04. The ADE, its panes and its chords exist on all three, with the same
  defaults.
- **Speed:**
  - PERF-01/02: the FX thread is for the scene only.
  - PERF-03: a generation guard on every session's async results.
  - PERF-06/07: streamed transcript text and terminal output arrive in batches at least 16 ms apart.
  - PERF-08: the transcript and sidebar are virtualised.
  - PERF-11: bounded transcripts and logs.
  - PERF-13: a closed ADE window releases its listeners and timers.
  - PERF-14/15: only the sidebar and the selected session are built before the first frame. Panes build on
    first open.
  - PERF-23: the sidebar filter and Problems filters are debounced.
- **Keyboard:**
  - KBD-01/03/04: every action is a command with a catalog title and description, and is grayed with a reason
    when it can't run.
  - KBD-05: palette chords.
  - KBD-07: pickers are in-scene overlays.
  - KBD-13: chords on labels come from the keymap.
  - KBD-15/16: Tab and the focus ring.
  - KBD-18: real switches.
  - KBD-21: the `.mac` keymaps bind the same commands.
- **Accessibility:**
  - ACC-01/02: names and roles on the drawn rows and cards.
  - ACC-05: status shapes.
  - ACC-06: region cycling.
  - ACC-08: the selected picker row is announced.
- **Window shell:**
  - WIN-01: status bar on.
  - WIN-03: menu in the header bar.
  - WIN-08: size, position and open sessions are restored from `ade-state.json`.
  - WIN-11: Cancel left of the action.
  - WIN-12: UI zoom.
  - WIN-13/14: one Quit.
  - WIN-16: echo area, amber for waiting, red for errors.
- **Colour and type:**
  - ICON-01: Inter by scene stylesheet.
  - ICON-07/08: state tokens only, no fixed colours.
  - ICON-09/10/11: contrast.
  - ICON-12: one focus ring.
  - ICON-15/16: light, dark, and follow the system.
  - ICON-18: state colours never decorate.
- **Toolbars and panes:**
  - TBAR-01/03: icon buttons get a tooltip and an accessible name with the chord.
  - TBAR-02: stripe buttons stay out of Tab.
  - TBAR-08: every stripe and header action is also in the menus and the palette.
  - TBAR-12: stripe names.
  - TABS-13: `tool.<id>` for every pane.
  - TABS-15: pane state restored.
  - TABS-19: closing the focused pane returns focus to the transcript.
  - TABS-22: a stripe spinner while a pane has work under way.
- **Menus:**
  - MENU-01/02/15/16: the in-window bar's rows are commands with their chord.
  - MENU-05/07/08/09: right-click menus on rows, hunks and tool cards, closed by a press outside or Esc, opened
    by Shift+F10.
  - MENU-12: Delete (session row) and Undo Hunk (Diff pane row) are styled as danger. Archive is not: it can be undone.
  - MENU-17: the menu bar is reachable from the keyboard.
- **Notifications:**
  - TRAY-09/10: one notifier, only when the ADE is not in front. Each kind (waiting, done, failed) has its own
    switch.
  - TRAY-11: the sidebar always shows the state too.
  - TRAY-12: the waiting count on the dock badge.
- **Settings and state files:**
  - SET-04/05/06: the "Start with" setting applies live, reaches the IDE window, and has a palette command.
  - SET-09/11/22: `ade-state.json` has a schema version, is clamped on read, and is written atomically.
- **Command line:**
  - CLI-01: `--ade` and `--ade --project X` are in `--help`.
  - CLI-07: a second launch hands them to the running instance.
  - CLI-12: an unknown option stops the launch.
- **Translation:**
  - INTL-04: the layout holds at 1024 px in German. The pane closes first, then the sidebar collapses.
  - INTL-07/08: every string comes from the catalog.
  - INTL-13: modifier names are never translated.
- **Palette and pickers:**
  - PAL-01/02: one palette per window, listing every command.
  - QOPEN-01/02/07/10: project, branch, agent and model use the one picker, which cancels with the keymap's
    cancel chord and has a placeholder when empty.
- **Empty state:** WELC-02/04/08. The first-run screen replaces a Welcome page.
- **Destructive actions:**
  - CONF-01/07: Archive, Undo hunk and Undo all can be taken back, so they offer Undo instead of asking.
  - CONF-02/03/13/14: deleting a worktree with unmerged commits asks, names the branch, and uses a red "Delete
    worktree" button that is not the default.
- **Find:**
  - FIND-01/02/06/07/16: a find bar in the transcript, terminal and viewer.
  - FIND-03: a filter box over the sessions list.

## Open questions

1. **One end-of-turn box, or a pinned task list plus a wrap-up card?** The UX comparison
   (`docs/ade-ux-comparison-2026-12.md`, [PR 2155](https://github.com/adriandeleon/Editora/pull/2155)) suggested one
   box at the end of the transcript, as Claude Code does, and it was built (PR #2194). **Settled 2026-12-09 by adl:
   the two cells.** The task list is pinned over the transcript and the wrap-up card is the transcript's last entry.
   Since P2 (2026-12-13) the wrap-up card is each turn's footer, with the recap in the latest
   ([ade-transcript.md](ade-transcript.md#turns)).
2. **Group the sidebar by project or by state?** **Settled 2026-12-09 by adl: by project.** Waiting sessions come
   first in their group and show in the header count, and Ctrl+Alt+W jumps to them. The status grouping the
   comparison suggested ("Needs you" on top, then Working, Ready to merge, and Done) was one click away (PR #2206)
   until the IDE's projects became the sidebar's tree ([ade-projects.md](ade-projects.md), 2026-12-10): it went, a
   Needs you group stays over the projects, and Ready to merge is a check badge on the row's pull request icon.
3. **Permission scope.** The card offers the agent's options (once, this session, deny). The comparison
   suggests also offering Always and a command-prefix rule. That needs agent support beyond ACP's option kinds.
4. **⌘⌥W on macOS** is "Close all windows" in many Mac apps. Editora binds nothing there today. If that matters,
   the `.mac` keymaps can use another chord for `ade.nextWaiting` (KBD-21 allows that).
5. **Status colours** differ from the plan doc (see Status of a session). Confirm before M3.
