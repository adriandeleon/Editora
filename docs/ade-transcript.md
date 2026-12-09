# ADE transcript

Status: built for M3 on `feat/ade`. The ADE window does not exist yet: the component is tested on its own, and M3
puts it in the window's centre column.

`com.editora.ui.AdeTranscript` is the ADE window's transcript. It is a second `TranscriptView` of a chat's
`com.editora.session.TranscriptModel` (M1a, [subsystems/ai.md](subsystems/ai.md#the-transcript-model)). The IDE's AI
Agent panel is the first one, through `AgentPanelView`. Both can show one chat at once and stay in step.

| Working, Editora Light | Working, Editora Dark |
|---|---|
| ![Working, light](images/ade-transcript/ade-transcript-working-light.png) | ![Working, dark](images/ade-transcript/ade-transcript-working-dark.png) |
| **End of turn, Editora Light** | **End of turn, Editora Dark** |
| ![Done, light](images/ade-transcript/ade-transcript-done-light.png) | ![Done, dark](images/ade-transcript/ade-transcript-done-dark.png) |
| **A plan waiting for approval, Editora Light** | **A plan waiting for approval, Editora Dark** |
| ![Plan, light](images/ade-transcript/ade-transcript-plan-light.png) | ![Plan, dark](images/ade-transcript/ade-transcript-plan-dark.png) |

`AdeTranscriptShotsFxTest` writes these shots when run with `-Deditora.test.shots=<dir>`.

## What it shows

| Model event | What the transcript shows | Cell |
|---|---|---|
| `UserPrompt` | The prompt as a rounded card, with the context the editor sent under it, muted. | own (`.ade-prompt`) |
| `AgentText` | The reply as Markdown. Chunks join one entry until another entry follows or the turn ends. | `MarkdownRenderer` |
| `Thought` | One closed line: "Thinking…", then "Thought for 4 s". Opening it shows the text. | `AgentThoughtBlock` |
| `ToolCall` | One compact row per call: kind icon, title, diff badge and status glyph. An update changes the row in place. | `AgentToolCard` |
| `ToolLine`, `Line` | A muted line; a tool line gets the ⚙ glyph. | own |
| `Failure` | "The turn failed", the message, and Retry when the turn can be sent again. Retry works once. | own (`.agent-error`) |
| `Permission`, `PermissionSettled` | The permission card. The first answer from any view wins. A plan request also makes the box's plan wait. | `AgentPermissionCard` |
| `TurnSummary`, `TurnFiles` | One line of history: "✎ 2 files changed", the lines added and removed, and a link per file. The turn's recap and buttons are the box's. | own (`.ade-wrapup-line`) |
| `Plan` | The end-of-transcript box's live plan: "Tasks · 2 of 4", a progress bar, and one row per task (☐ ◐ ☑). | `AdeTurnBox` |
| `Busy` | A spinner and "Working…" under the last entry. When the turn ends, the reply and thought close, unfinished calls show stopped, and the box folds to its recap. | own |
| `Cleared` | Everything goes. | — |
| `Title` | Kept for the window's header (`title()`). | — |
| `ModeLabel` | Nothing shown; the box checks whether a plan mode it waits on was left. | — |
| `AgentLabel`, `ModelLabel`, `Usage`, `ContextUse` | Nothing: the ADE window's header and composer show these (M3). | — |

The root has the `agent-panel` style class as well as `ade-transcript`. The shared cells keep the panel's rules in
`app.css`, as `ade-ui-design.md` (Reusing the IDE agent cells, item 1) planned. The `.ade-*` rules after them set what
the ADE draws its own way:

- the prompt card;
- the tool rows: no box, just a rule on the left;
- the wrap-up line;
- the end-of-transcript box;
- the working row.

They use only theme roles (`-color-*`) and the state colours (`-state-accent`), so Editora Light, Editora Dark and
every other theme work.

### Replies

Replies use the same pipeline as the panel. `MarkdownRenderer.parseForRender` runs off the FX thread (the
`AdeTranscript.parse` site, PERF-01). `MarkdownRenderer.renderDocument` builds the nodes with `DATA_ONLY` images. A
streaming render shows an open code fence as plain code. The panel's split rendering (`AgentStreamSplit`, settled
blocks kept) lives in private `AgentPanel` code. That class is out of bounds while M1b refactors it, so the ADE
re-renders a streaming reply whole, at most every `AgentPanel.RENDER_INTERVAL_MILLIS`. A finished reply renders once
more, whole. A reply keeps `AgentPanel.MAX_ENTRY_CHARS` characters and notes how many were cut.

The panel also wires inline-code paths and code-block actions (Insert, New Tab). That code is private in
`AgentPanel` too. The ADE gets it when that code moves to a shared `Transcript` piece (`ade-ui-design.md`, item 4).

## The end-of-transcript box

`AdeTurnBox` is one box under the transcript, above the composer (UX comparison item 8). It replaces the task list
that was pinned over the transcript (`AdePlanCard`, gone) and the wrap-up card at the end of each turn. It has four
states:

| State | When | What it shows |
| --- | --- | --- |
| Hidden | No turn yet; or a turn works and has no plan (the working row says so) | Nothing |
| Working | A turn works and the agent sent a plan | ◐ "Tasks · 2 of 4", a progress bar, one row per task with its glyph (☐ ◐ ☑) and status colour. Open while tasks are left |
| Plan | The agent's plan waits for the user (see Plan actions) | ◇ "Plan ready for review · 3 tasks", the tasks, and Implement, Approve only, Reject, Open plan |
| Done | The turn ended | One line: ✓ "Done" (✗ "Failed"), "Tasks: 3 of 4 done", "2 files changed" with +N −M, what was answered on a plan; then at most one question and two buttons |

- **Folding.** The head (chevron, glyph, title) is a button: Enter, Space or a click folds or opens the rows. Working
  opens by itself while tasks are left; Plan opens; Done is one line, and opening it shows the tasks and the changed
  files with their links. A choice the user made holds until the box changes state (a turn ends, a plan comes to
  wait) or the next plan starts.
- **The recap's question and buttons are a hook for M5.** `AdeTurnBox.Asker` gets a `Recap` (failed or not, tasks
  done of all, files and lines changed, the turn's `TurnActions`, the plan note) and returns an `Ask`: at most one
  question and two `Action`s, the first drawn as the main button. `Ask` refuses a third. It is asked once per recap
  that changes, never per transcript event. Until M5 sets its own (`setAsker`), `WRAP_UP` offers the wrap-up card's
  Review and Undo when the turn changed files, and nothing else. Keep All and Save All stay on the IDE panel's
  wrap-up card: in the ADE they belong with the Diff pane's Mark as reviewed (M4, UX comparison item 3).
- **Older turns.** The box is the latest turn's. A turn that changed files leaves one line in the transcript's history
  (`.ade-wrapup-line`), with its counts and file links, and no buttons.
- **Data.** The box reads only model events the transcript already gets: `Plan`, `Busy`, `UserPrompt`, `Failure`,
  `Permission`, `PermissionSettled`, `TurnSummary`, `TurnFiles`, `ModeLabel`, `Cleared`. The Plan and Tasks panes
  read the same events, so all three show the same plan ([ade-side-panes.md](ade-side-panes.md)).

### Plan actions

ACP has no message for "approve this plan". Agents use one of two things it does have, and `AdePlanApproval` (pure,
`AdePlanApprovalTest`) recognises both:

| How the agent asks | Recognised by | Implement | Approve only | Reject | Open plan |
| --- | --- | --- | --- | --- | --- |
| **A permission request**, mid-turn. Claude Code's `ExitPlanMode` asks "Ready to code?" with "Yes, and auto-accept edits" (`allow_always`), "Yes, and manually approve edits" (`allow_once`) and "No, keep planning" (`reject_once`) | The request's tool call has kind `switch_mode` and an allow option | Answers the first `allow_once` (else `allow_always`): the agent leaves plan mode itself and goes on, its edits still asking | The same answer, then the turn is stopped (`session/cancel`), because the agent goes on with the work as soon as it is allowed | Answers `reject_once` (else `reject_always`); a comment goes as a prompt once the turn ends | Shows the Plan pane, with the plan's text |
| **A plan mode.** The turn ends with the plan written, and the agent stays in its plan mode (`session/set_mode` leaves it) | The turn ended (not failed) and the session's current mode is a plan mode: id or name is the word "plan" or "planning" | Switches to the implementing mode, then sends "Implement the plan." | Switches to the implementing mode; sends nothing. "Plan approved: your next prompt starts the work" | Keeps the plan mode; a comment goes as a prompt | Shows the Plan pane |

- **The implementing mode** is the first of `default`, `code`, `edit`, `agent`, `build`, `write`, `act` the agent
  offers, else its first mode that is not a plan mode, not `ask`, and not one that acts without asking (`bypass`,
  `yolo`, `auto`, `full`, `danger`, `trust`). With none, Implement and Approve only are disabled and say why; Reject and
  Open plan still work. Implement answers a request with `allow_once` for the same reason: approving a plan never
  widens what the agent may do without asking. "Implement with auto-accept" is the request's own card in the
  transcript, or the mode picker.
- **An agent with neither** never has a plan waiting. Its plan shows live while it works, and the box goes straight to
  the recap.
- **The answer is the chat's.** A request answered in the box is settled in the model, so the card in the transcript
  and the IDE panel show it answered; one answered on a card makes the box stop waiting. The box keeps the card's
  grace period (`AgentCoordinator.PERMISSION_GRACE_NANOS`) against a stray click as the plan appears.
- **Comments as prompts.** Reject's comment ("I rejected the plan. Revise it: …") and a comment written on the Plan
  pane go through `AdeSessions.sendAfterTurn`: sent now when no turn runs, else held by a one-shot view of the chat's
  model and sent when its `Busy(false)` comes, to that chat even if another is shown by then. When that chat can no
  longer take it then (its agent ended with the turn, its IDE window moved on), nothing resumes for it: the comment
  goes to that chat's composer, at once when it is shown, else when it is next shown, and the echo area says so
  (`ade.plan.notSent`, `ade.plan.notSentHidden`; ADE review 2026-12 round 2, A4).
- **Where it lives.** `AdeTranscript.setPlanHost` gives the box an `AdeTurnBox.PlanHost`: the chat's modes and current
  mode, switch mode, send after the turn, stop the turn, show the Plan pane. `AdeSessions.ChatPlanHost` implements it
  for a chat the ADE runs and for one an IDE window runs (through that window's `AgentSession`).
- **Not kept.** A plan mode plan rejected without a comment still has the agent in plan mode. Shown again later (another
  chat, then back), the box offers the plan again, as the agent's state says.

### Keyboard and access

- The box is a region of its own in the window's region cycle (`window.other`, Alt+PgDn / Alt+PgUp, `C-x o`):
  sidebar → transcript → box → side pane, while the box shows (`AdeController.Content.endBox`, ACC-06). The cycle
  focuses its head.
- Its head is a button named by its title, with "Press to fold" or "Press to show the tasks" as help. Implement,
  Approve only, Reject and Open plan are buttons in the Tab order, named by their text; a disabled one says why on a line beside
  them and in its accessible help (KBD-04). Reject's comment field is named; Enter sends, Esc goes back to the buttons.
- The state is never colour alone (ACC-05): each state has its own glyph (◐ ◇ ✓ ✗) and each task its own (☐ ◐ ☑).

### Tests

| Test | What it covers |
| --- | --- |
| `AdeTurnBoxFxTest` | The states as a turn runs, ends, fails and clears; the live plan; folding; the recap's files, Review and Undo, the `Asker` hook and its two-button limit; no rows built or asks while folded or hidden; Implement, Approve only, Reject with a comment and Open plan for a plan request and for a plan mode; the grace period; no safe mode to implement in; an agent with neither; names and focus |
| `AdePlanActionsFxTest` | Against `FakeAcpAgent` in the ADE window: Implement leaves a plan mode and the agent gets "Implement the plan." in Code; a Claude Code style request rejected with a comment, then implemented; Open plan shows the plan's text; a Plan pane comment about the selected task reaches the agent; the region cycle reaches the box |
| `AdePlanApprovalTest` | Which requests and modes are a plan waiting, and which answer and mode each action picks |

`FakeAcpAgent` has a `plan` scenario (a plan mode, the session in it; each prompt echoed with the mode) and a
`#planask` prompt (Claude Code's `ExitPlanMode` request; an allow answer sends `current_mode_update`).

### The IDE panel keeps its own plan box and wrap-up card

The AI Agent panel does not adopt the box in this change:

- the panel's plan checklist and wrap-up card are covered by its own tests, and the panel ships on `master` while the
  ADE is alpha on `feat/ade`;
- the plan actions need a `PlanHost`, which the panel's `AgentCoordinator` would have to provide, with its own Stop,
  mode picker and prompt queue;
- the dogfood check (ade-plan.md) is meant to compare the two layouts before either is changed for the other.

`AdeTurnBox` takes only a model, a `PlanHost`, a clock and a file opener, so the panel can adopt it after the dogfood
check without changes to the box.

## A long chat stays fast

The transcript is a Flowless `VirtualFlow`, the one the editor and the Run console use. Every event becomes an
`AdeTranscriptEntry`, which is plain data. The flow builds a node only for the entries on screen. The last
`NODE_CACHE` (120) built nodes are kept, so scrolling back does not render a reply again. An entry whose node was let
go rebuilds it from its data, in its current state: a call finished since, or a permission answered in the IDE.
Entries still changing are never let go:

- a reply still streaming;
- a thought still going;
- a call still running;
- a permission card still waiting.

The view stays inside the model's own bounds (`TranscriptModel.MAX_ENTRIES`, 20,000, and `MAX_CHARS`, 1 M
characters). Past them, the oldest entries go in one list change.

`AdeTranscriptCostFxTest` budgets this in counts, not times, like `PerfBudgetFxTest`. Each value is printed as a
`PERF-BUDGET ade_transcript.*` line:

| Measured on 2026-12-08 (Linux, headless, 900×700) | Value | Budget |
|---|---|---|
| Nodes built to show the end of a 20,000-entry chat (16,000 entries) | 39 | 50 |
| Scene nodes under the transcript then | 430 | 540 |
| Entries holding a node after jumping to the start, the middle and the end | 117 | `NODE_CACHE` (120) |
| Entries after 24,000 more arrive live | 20,000 | `MAX_ENTRIES` |
| Attaching late to the 20,000-entry chat | 10–17 ms | printed, not budgeted |

### The box's cost

The box never sees reply or thought chunks: the transcript's switch hands it only the events in Data above, which
come a few times per turn. While the box is hidden it works out nothing. While it is folded, a new plan changes only
its head line; the task rows are built when they show, once, for the latest plan. The recap's question and buttons are
asked for once per recap that changes. `AdeTurnBoxFxTest.foldedOrHiddenItBuildsNoRowsPerPlanAndNothingForReplyChunks`
counts both (`rowBuilds`, `asks`): 50 plans and 50 chunks while folded build no row; 100 chunks and thoughts later
build and ask nothing.

## Attaching late

`attach()` asks the model for what it kept (`TranscriptModel.attach`). While the replay runs, entries collect in a
list. They go into the flow in one change, and the view opens at the end of the chat. Then every event arrives as it
happens. The replay keeps state as it was:

- A permission answered before the view came shows answered (`AgentPermissionCard.settledElsewhere`). One still
  waiting can be answered here.
- A tool call shows its latest status.
- A reply that is still streaming goes on growing with the next chunk.

The view did not see the time a replayed call or thought took, so it shows none. A thought then says "Thought"
(`agent.thought`), not "Thought for 0.0 s". A call begun before the view came and finished after shows no duration.
Without that rule, a start of 0 made such a call show "10427 min".

## Permissions in two windows

A card answered here calls `TranscriptModel.settlePermission`. The model tells every view, and the other cards show
the answer. `answerPermission(kind)` answers the oldest request still waiting, as the `agent.permission.*` commands
do in the panel. If the request's card was never built (scrolled out of view), it settles the request through the
model directly. The grace period against a stray click (`AgentCoordinator.PERMISSION_GRACE_NANOS`) applies to a card
that is shown. `AdeTranscriptFxTest.aRequestAnsweredInOneViewIsAnsweredInTheOther` checks both directions against a
real `AgentPanel` and `AgentPanelView`.

## Keyboard

The transcript is a focus stop. Page Up and Page Down scroll it. Ctrl+Home goes to the start and Ctrl+End to the end
(Cmd on macOS). After the user scrolls up, the transcript stops following its end. It follows again when they scroll
back to the end, press Ctrl+End, or send a prompt. The cards keep their own keys: a tool row's head and a thought
open with Enter or Space, and the permission card's buttons are in the Tab order.

## Not done here

- **Header and composer.** The title, agent, model, mode, usage and context meter are M3's window chrome.
- **Shared markdown wiring.** Clickable inline-code paths and code-block actions wait for the `Transcript`
  extraction out of `AgentPanel`. The same goes for the panel's tail-only streaming render.
- **Card changes from the design.** Fixed permission labels with chord chips and "Answered in the IDE window" need
  model events that do not exist yet: who answered. Those come with M3.
- **Recap buttons that act** (M5, UX comparison item 8): `AdeTurnBox.Asker` is the hook.
- **The IDE panel** keeps its own plan box and wrap-up card (see above).
- **Step groups.** The panel folds quiet calls into one `AgentStepGroup` line. Here each call is its own row.
- **Find in the transcript** (FIND-01/02): M3, with the window's find bar.
