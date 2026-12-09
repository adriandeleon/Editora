# ADE side panes: Plan and Tasks

The first part of milestone M4 in [ade-plan.md](ade-plan.md). The ADE window's right-hand column now holds a real
side pane, chosen from a stripe of eight pane buttons. Two panes work: **Plan** and **Tasks**. The other six (Diff,
Terminal, Files, Run / Test, Problems, PR) say they arrive in a later build, because they need the session's project
services from M2.

The visual design is in [ade-ui-design.md](ade-ui-design.md) (Layout, Keyboard).

| Class | Package | What it is |
| --- | --- | --- |
| `AdeController.Panes` | `com.editora.ade` | The window's view of the panes: the column, the stripe, which pane is on screen, focus |
| `AdePanes` | `com.editora.ui` | Implements `Panes`: builds panes on first show, has only the pane on screen follow the chat |
| `AdePane` | `com.editora.ui` | One pane: its view, `follow(model)`, `focus()` |
| `AdePlanPane` | `com.editora.ui` | The shown chat's current plan, live |
| `AdeTasksPane` | `com.editora.ui` | The shown chat's task lists, newest first |
| `AdePanes.Later` | `com.editora.ui` | The placeholder for a pane that needs M2 |

`AdeSessions` (the window's `Content`) owns the `AdePanes` and gives it to the window through `Content.panes()`.
Only `AdeWindows` references `com.editora.ade` from classes the IDE loads; `AdePanes` is built by `AdeSessions`, so it
is loaded only when an ADE window opens (`AdeClassesNotLoadedTest`).

## Who decides what

- **The window decides which pane shows.** `AdeController` registers one command per pane, `tool.ade<Pane>`:
  `tool.adeDiff`, `tool.adePlan`, `tool.adeTasks`, `tool.adeTerminal`, `tool.adeFiles`, `tool.adeRunTest`,
  `tool.adeProblems`, `tool.adePr` (TABS-13). Running a pane's command shows that pane and moves the focus into it.
  Running it again while that pane shows hides the column; if the focus was in the pane, it goes back to the
  transcript column (TABS-19). The pane and whether the column shows are kept in `ade-state.json` (`pane`,
  `paneVisible`, already in schema 1), so the window opens the way it was left (TABS-15).
- **The sessions decide which chat the panes follow.** `AdeSessions` calls `AdePanes.follow(model)` with the shown
  chat's `TranscriptModel` when it shows a chat, and `follow(null)` when it shows a closed chat, the empty state, or
  the window closes.
- **Only the pane on screen listens.** `AdePanes` passes the model on to the pane on screen and nothing else. When the
  pane changes, the old pane gets `follow(null)` and the new one `follow(model)`. When the column hides, the pane gets
  `follow(null)`. `follow` detaches the pane from the model it had before it attaches to the new one, so a chat that is
  no longer shown cannot update a pane.

## The stripe and the menu

The stripe sits at the window's right edge, outside the split, so it stays when the column hides. It reuses the IDE's
`tool-stripe` styles. Each button:

- shows the pane's icon, and is marked `:open` while its pane shows;
- is named by the pane's title plus its command's chord when the keymap has one, as tooltip and accessible text
  (TBAR-01, TBAR-12);
- stays out of Tab (TBAR-02);
- runs the pane's command through the window's registry, so a press does exactly what the command does.

Window ▸ Side Panes lists the same eight commands, each row titled with its pane's name (TBAR-08, MENU-01). The Command Palette is not in the ADE yet.

**No default chords yet.** The design gives the panes Ctrl+Alt+1…8 (`C-M-1`…`C-M-8` in Emacs). Like the other
ADE-only commands (`ade.*`, [ade-sessions.md](ade-sessions.md)), they get no keymap entry in this PR:
`CommandSweepFxTest` requires every keymap chord to name a command an IDE window registers. Teaching the sweep about
ADE-only commands is one follow-up for all of them. Until then the panes are reached through the menu, the stripe, and
the region cycle.

## Right-click menus and Copy

Both lists have a right-click menu (MENU-05), opened by Shift+F10 or the Menu key too (`RowMenus.install`). Each row
is a command that `AdePanes.register` adds to the window's registry. A command acts only while its pane shows:

| Command | Pane | Copies |
| --- | --- | --- |
| `ade.plan.copyTask` | Plan | The selected task, as a Markdown checklist line. The keymap's Copy chord does the same. |
| `ade.plan.copyPlan` | Plan | The whole plan, as a Markdown checklist |
| `ade.tasks.copyList` | Tasks | The selected task list's head line, then its tasks as a checklist. The keymap's Copy chord does the same. |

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
end-of-transcript box under the ADE transcript (`AdeTurnBox`, [ade-transcript.md](ade-transcript.md)) and the IDE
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
- **The plan waiting for approval.** While the agent asks for its plan to be approved in a permission request (Claude
  Code's `ExitPlanMode`, see Plan actions in [ade-transcript.md](ade-transcript.md)), the plan it sent shows over the
  tasks, whole, in a read-only text area: "The plan the agent asks you to approve". Such an agent sends its plan as
  text, often with no task list, so this is what the box's **Open plan** shows. It goes when the request is answered
  anywhere, when it ends unanswered, or when the next prompt starts a turn.
- **Comments go to the agent.** Under the tasks, a field takes a comment on the plan; **Send to agent** (or
  Ctrl+Enter, Cmd+Enter on macOS) sends it to the shown chat's agent as a prompt: "A comment on your plan: …", or,
  with a task selected, "A comment on the task "Fix the bug" of your plan: …". While a turn runs the comment is held
  and sent as the turn ends (`AdeSessions.sendAfterTurn`), and the pane says "Sends when the agent's turn ends". Send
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

## Performance

The rule: **a pane that is not visible does no work per transcript event.**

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

## Tests

| Test | What it covers |
| --- | --- |
| `AdePlanActionsFxTest` | Open plan shows the Plan pane with the waiting plan's text, gone once answered; a comment about the selected task reaches `FakeAcpAgent` as a prompt |
| `AdePanesFxTest` | Copy rows and commands, as Markdown; Plan updates live; glyphs, priority, spoken rows; late attach; switching chats with no stale updates; hidden panes detached; Tasks order, states, bound and clear; one redraw per replay; stripe names and `:open`; placeholders |
| `AdeSidePanesFxTest` | The `tool.ade*` commands show, hide and focus panes, and `ade-state.json` keeps the choice; a hidden column stays hidden on reopen; Window ▸ Side Panes; the region cycle reaches and skips the pane; the pane follows the chat the sidebar shows |
| `TranscriptModelTest` | One `PlanRun` per turn, `arrived` kept and `updated` moved, empty plans ignored, the bound, `clear()` |
| `AcpJsonTest` | A plan entry's `priority` is parsed, and is empty (never null) when absent |

Line coverage of the new ui classes from these tests: `AdePanes` 98 %, `AdePlanPane` 98 %, `AdeTasksPane` 98 %, above
the 89 % that the `ui` floor needs ([ade-sessions.md](ade-sessions.md)).

## Not done here

- The other six panes (M4, after M2's project services): Diff, Terminal, Files, Run / Test, Problems, PR.
- Default chords for `tool.ade*`, with the other ADE-only commands (see The stripe and the menu).
- A stripe spinner while a pane has work under way (TABS-22). Plan and Tasks have none.
- Clicking a task to jump to where the agent worked on it. ACP plan entries carry no location.
