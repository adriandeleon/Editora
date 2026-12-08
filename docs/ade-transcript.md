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
| `Permission`, `PermissionSettled` | The permission card. The first answer from any view wins. | `AgentPermissionCard` |
| `TurnSummary`, `TurnFiles` | The wrap-up card: files changed, Keep All, Save All, Review, Undo, and a link per file. | `AgentTurnSummary` |
| `Plan` | The task list pinned over the transcript: "Tasks · 2 of 4", a progress bar, and one row per task (☐ ◐ ☑). | `AdePlanCard` |
| `Busy` | A spinner and "Working…" under the last entry. When the turn ends, the reply and thought close, unfinished calls show stopped, and the task list folds to its head. | own |
| `Cleared` | Everything goes. | — |
| `Title` | Kept for the window's header (`title()`). | — |
| `AgentLabel`, `ModelLabel`, `ModeLabel`, `Usage`, `ContextUse` | Nothing: the ADE window's header and composer show these (M3). | — |

The root has the `agent-panel` style class as well as `ade-transcript`. The shared cells keep the panel's rules in
`app.css`, as `ade-ui-design.md` (Reusing the IDE agent cells, item 1) planned. The `.ade-*` rules after them set what
the ADE draws its own way:

- the prompt card;
- the tool rows: no box, just a rule on the left;
- the wrap-up card;
- the pinned task list;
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
- **Card changes from the design.** Fixed permission labels with chord chips, "Answered in the IDE window", and a
  wrap-up recap with pills need model events that do not exist yet: who answered, and the recap. Those come with M3.
- **Step groups.** The panel folds quiet calls into one `AgentStepGroup` line. Here each call is its own row.
- **Find in the transcript** (FIND-01/02): M3, with the window's find bar.
