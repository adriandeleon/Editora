# Agent layout ("harness view"): design review, 2026-12-06

What the agent-first view of Editora looks like on master today (`b0fa0a9b1`, with #2067 and #2077), set
against the "Editora Harness Mode" proposal's mockup (page 2 of the PDF) and against agent-first tools
(terminal coding agents such as Claude Code, Codex CLI and OpenCode; chat-first IDE panes such as Cursor's
agent view, Zed's agent panel and the Claude desktop Code tab). Investigation only. Nothing here is built
yet. The ranked plan and the decisions for adl are at the end.

Background: [agent-harness-plan.md, "Folded in from the Harness Mode proposal"](agent-harness-plan.md). That
section kept the runtime, tool cards, approvals, composer, run/test, resume and compaction, and turned the
proposal's second shell into one more layout of the same window (`view.agentLayout`). This review looks only
at how that layout looks and feels, not at the runtime.

> **Later (2026-12-08):** "no second shell" was superseded narrowly by
> [ADR 0022](decisions/0022-ade-window-profile.md). The ADE is a second window profile over shared sessions and
> per-folder services. The agent layout reviewed here stays the IDE's own mode.

## How the screenshots were taken

A throwaway FX test (not committed) built a real window with `FxWindowFixture`, opened a small project, turned
the AI Agent on, applied Editora Light or Editora Dark, set the stage to 1440×900, called `setAgentLayout(true)`
and filled the panel through its public API (`appendUserPrompt`, `appendChunk`, `toolCall` with read, search,
edit-with-diff and execute cards, `setUsage`, `setContextUse`, three Chats entries). It wrote
`scene.snapshot` at 2× with `FxTestSupport.writeShot`. The shots here are scaled down to 1440 px wide.

The narrow-chat bug did not show up: the test toggled the layout off and on once the window had settled, as
suggested. Tool card times read "0.0 s" because the cards were filled instantly.

## The proposal's mockup

![Proposal mockup, page 2](images/harness-view-review-2026-12-06/00-proposal-mockup.png)

Five things define it: (1) one top bar naming the product, project and branch; (2) a left column with
**Sessions** and, under it, **Workspace** links (Files, Changes, Terminal, Tests, Problems, MCP servers);
(3) a single reading column holding the session title, the prompt, the agent's text, **compact one-line tool
steps** ("+ Read AuthenticationService.java") and an **inline diff card** with "Open native diff view";
(4) a composer card with the mode and model inside it; (5) a thin status line (`HARNESS | LSP: Java | Context &
usage`). There is no toolbar, no editor tab strip and no tool-window stripes.

## What is on master

| | Light | Dark |
|---|---|---|
| Agent layout, new chat | ![](images/harness-view-review-2026-12-06/01-agent-layout-empty-light.png) | ![](images/harness-view-review-2026-12-06/01-agent-layout-empty-dark.png) |
| Agent layout, a finished turn | ![](images/harness-view-review-2026-12-06/02-agent-layout-chat-light.png) | ![](images/harness-view-review-2026-12-06/02-agent-layout-chat-dark.png) |
| A tool card opened a file ("editor beside the chat") | ![](images/harness-view-review-2026-12-06/03-editor-beside-chat-light.png) | ![](images/harness-view-review-2026-12-06/03-editor-beside-chat-dark.png) |
| Layout turned off (normal IDE layout) | ![](images/harness-view-review-2026-12-06/04-ide-layout-light.png) | ![](images/harness-view-review-2026-12-06/04-ide-layout-dark.png) |

### What works

- **It is the same window.** Switching keeps buffers, LSP and the running chat by construction, which is the
  proposal's "Continuity" goal, met without a second shell.
- **The transcript is already the proposal's content model.** User turn, streamed Markdown, a card per tool
  call with a kind icon, status and time, an edit card that says `+2 −1 No problems`, a command card that
  highlights the command line. The proposal's Sessions column exists as Chats (#2077) and auto-shows at
  ≥ 760 px.
- **Both themes are clean.** No unthemed controls, the accent (teal) is used sparingly, and the dark theme's
  contrast is good.
- **The empty state teaches.** "Ask the agent", what it can do, a starter ("Review my uncommitted changes")
  and the `@` and `/` hint.
- **The composer has the right parts:** context chips (the open file's chip appears in shot 03), Add context,
  Attach files, mode, model, tokens, cost and a context meter.

### Gaps

**G1. The layout is one bit: "is the AI Agent tool window maximized".** `agentLayoutOn()` is
`toolWindows.isMaximized(agentToolWindow)`, and `revealEditorBesideAgent()` simply un-maximizes. So the
moment a tool card opens a file (shot 03) the window is the normal IDE layout again (shot 04 is the same
picture), the status bar says "Agent layout off", the toolbar, the Welcome tab, the bottom tool strip and
the right stripe all come back, and nothing brings the chat-only view back except running the command
again. The proposal's "open a native editor in a split only when needed, then go back" has no "go back".
This is the root of most of the gaps below.

**G2. Full IDE chrome around the chat.** In the agent layout the menu bar, the whole toolbar (new/open/save,
undo/redo, split buttons, a run-configuration combo reading "No configurati…", the project combo, a
"snapshot" label, settings), the right tool-window stripe, the bottom Terminal/Output strip and the full
status bar all stay. Roughly 130 px of the 900 px height and 30 px of width are chrome the conversation does
not use. Terminal agents and chat-first panes show the conversation, one line of context above it and one
status line below.

**G3. Two headers.** The tool window's title bar ("AI Agent", detach, restore, close) sits on top of the
panel's own header ("Idle", "Agent: Editora Agent", the chat title, detach again, chats, new chat, stop). A pop-out
button appears in both. "Idle" is a word in body text at the far left, where the eye starts reading.
The chat title is bold body text, not a title. In the proposal the title is the heading of the
conversation column.

**G4. The reply column and the cards do not line up.** In the wide layout the agent's prose starts about 140 px to the right of the cards
(it looks centred at a reading width; the cause is not traced yet), while the user turn, the tool cards and the composer span the full width (about 1,150 of the window's 1,440 px). The left edge zig-zags (shot 02). When the
panel is narrow (shot 03) the two line up, so this only appears in the layout meant to show off the chat.
Agent-first tools use one centred column of about 760–900 px for everything, cards and prompt included.

**G5. Density and hierarchy of tool steps.** Every tool call is a full-width bordered card about 40 px
tall, three reads take 120 px, and a card looks the same whether it read a file or changed one. The
proposal (and Claude Code, Codex) show reads and searches as quiet one-line steps and save the weight for
what changed. The **edit card is collapsed by default**: the diff that matters most, the proposal's "inline
diff card", is one click away, and there is no "Open diff beside the chat" link on it.

**G6. The user's prompt is in the monospace font.** "Implement refresh token rotation…" renders in the
editor font under a "You" label with a left rule. It reads like a log line or code, not a message.
Chat-first panes use the UI font in a soft filled block.

**G7. The composer.** It is three rows tall and the full width of the window. The placeholder ("Ask the
agent… (Enter sends, Shift+Enter for a new line)") is hidden whenever the prompt has focus, which in the
agent layout is always (shots 01 and 02 show an empty box). Mode and model sit in a footer row under the
box; in the proposal they are inside the composer card, where they read as settings of the next message.
The token and cost text and the meter also sit there, competing with mode and model.

**G8. The empty state before the agent starts.** In shot 01 the header shows only "Idle"; the agent's name,
mode and model appear only once a session exists, so the first screen does not say which agent or model
the user is about to talk to.

**G9. The Welcome tab and the editor area.** When the editor comes back beside the chat (shot 03) it brings
the Welcome tab with it, ahead of the file the agent showed. In the agent layout the editor area is a
viewer for what the agent touched; Welcome does not belong there. The split also gives the editor about half
the window with a minimap, whatever the chat needs.

**G10. Workspace links have no home.** The proposal's Files, Changes, Terminal, Tests and Problems live in
the left column. On master they are the right tool-window stripe (icons only), the bottom strip (Terminal,
Output) and menus. None of them shows a count, so the user cannot see "2 changed files, 6 tests passed,
0 problems" without opening each one. Opening any of them also leaves the agent layout (G1).

**G11. Keyboard flow.** No keymap binds `view.agentLayout`, `agent.newSession`, `agent.toggleChats` or a
"focus the prompt" command; they are palette-only. There is no key to go from a file back to the chat-only
view, and no key to walk the Chats list. The proposal's `Ctrl+Shift+H` (switch shell) is free in all five
keymaps; `Ctrl+J` (`snippets.insert`), `Ctrl+P` and `Ctrl+Shift+P` are taken. Enter-sends (not the
proposal's Ctrl+Enter) matches chat convention and should stay.

**G12. The status line says nothing about the agent.** It carries the last status message, Git, zoom and,
once a file is open, the caret, language, encoding and size. Usage and context live in the composer. The
proposal's status line is the agent's: mode, LSP state, context and usage.

## Proposed design

![Proposed agent layout](images/harness-view-review-2026-12-06/proposed-agent-layout.svg)

Numbers in the mockup are the ranked items below. In words: the agent layout becomes its own per-window,
per-project mode (like Zen), not a maximized tool window. It hides the toolbar, tool stripes and bottom
strip, keeps the menu bar, and shows one left column (Chats, then Workspace links with live counts), one
centred conversation column with the chat title as its heading, compact steps, an expanded diff card for
each edit, a composer card with mode and model inside, and an agent status line. Opening a file, diff,
terminal, tests or problems splits it beside the conversation *inside the agent layout*; `Esc` from that pane
or the same link closes the split and returns to chat-only.

## Ranked changes

Cost: **S** about a day or less, **M** two to four days, **L** a week or more. Ranked by how much each one
moves the view toward the mockup per unit of cost, with dependencies first.

| # | Change | Fixes | Cost |
|---|---|---|---|
| 1 | **One reading column.** In a wide panel, centre the user turn, prose, cards and composer in one column (max about 880 px at 100% zoom, scaled with `UiZoom`); align the Markdown wrap's padding with the cards. | G4 | S |
| 2 | **One header, a real title.** In the agent layout hide the tool window's title bar; make the chat title the column's heading (larger, bold) with "Agent · Mode · Model" under it; replace "Idle"/"Running" text with a small state dot or spinner with the word as its tooltip and accessible text; drop the duplicate detach. Show agent, mode and model before the first session. | G3, G8 | S |
| 3 | **Agent layout as a mode, not "maximized".** A per-window flag saved with the project (as `WorkspaceState` saves Zen), folded into `applyChromeVisibility`: toolbar, tool stripes and bottom strip hidden, menu bar and a slim status bar kept. `revealEditorBesideAgent` opens a split *inside* the mode (editor or tool pane beside the column, no Welcome tab, chat keeps at least 45%); `Esc` in the split or `view.agentLayout.closeSplit` returns to chat-only. The status bar's toggle and `view.agentLayout` leave the mode. `--agent` turns it on. This also removes the narrow-chat bug's trigger (opening and maximizing in one step). | G1, G2, G9 | L |
| 4 | **Workspace links under Chats.** A "Workspace" section in the Chats column: Files, Changes (count from Git status), Terminal, Tests (last run: passed/failed), Problems (count), Debugger, MCP servers. Each opens the existing native tool window as the split from item 3 (before item 3 lands: opens it docked). Counts from the services the status bar and tool windows already watch; no new watchers. | G10 | M |
| 5 | **Edit cards open, with actions.** An edit card shows its diff expanded (first 12 lines, then "N more") for the latest turn, collapsed for older turns; header `File  +a −r · problems`; "Open diff beside the chat" opens the native diff as the split; Keep/Undo where the change set already offers them. | G5 | S–M |
| 6 | **Composer card.** One row that grows to about 8; placeholder kept visible while focused (draw it as a label behind an empty field, or move the hint into the footer); mode and model as small menu buttons inside the card; usage and meter move to the status line in the agent layout. User turns in the UI font in a filled block. | G6, G7 | S |
| 7 | **Quiet steps.** Reads, searches, LSP lookups and other non-mutating calls render as one-line steps without a border; consecutive ones fold into "Read 2 files · Find references (4)" that expands. Edits, commands, tests, failures and permission requests keep the card. | G5 | M |
| 8 | **Agent status line.** In the agent layout the status bar shows `Agent · project · branch · LSP state · context used/size meter · cost`, then the last message. Ordinary status bar outside the layout. | G12 | S |
| 9 | **Keys.** Bind `view.agentLayout` to `Ctrl+Shift+H` (free in CUA, IntelliJ, VS Code, Sublime and Emacs keymaps; Mac `Cmd+Shift+H` to check), give `agent.newSession`, `agent.toggleChats` and a new `agent.focusPrompt` defaults, `Esc` in a split returns to the chat, Up/Down in the Chats list with Enter to open, `Alt+1…7` (or the IntelliJ-style tool-window keys) for the Workspace links. Every new chord gets the keymap guard test and the shortcut reference. | G11 | S |

Items 1, 2, 6, 8 and 9 are small, independent, and together fix most of what the screenshots show. Item 3
is the structural one; 4 and 5 are worth most after it. Item 7 is the largest visual change to the
transcript and can come last.

What it touches: `AgentPanel` (header, column, composer), `AgentToolCard`, `AgentSessionsSidebar`,
`MainController` agent-layout methods, `WindowViewModes` / `chrome` (as Zen does), `ToolWindowManager`
(split inside the mode), `app.css` agent rules, the keymaps and their reference, `user-docs` for the agent
layout, and the translations for any new strings. The Pauta checks and guard tests apply as for any UI
change. No hot path: the transcript renderer is untouched except for layout constraints, though item 7 should
still be measured with the stream tests' render counts.

## Decisions for adl

1. **Mode or maximized tool window?** Make the agent layout its own per-window mode (item 3, recommended),
   or keep "maximized AI Agent window" and only polish inside the panel (items 1, 2, 4–9)?
2. **How much chrome to hide** in the agent layout: toolbar, tool stripes and bottom strip hidden, menu bar
   and a slim status bar kept (recommended); or also hide the menu bar, as Zen can?
3. **Where workspace links live:** under Chats in the left column with counts (recommended, as in the
   proposal), in the header, or in the status line?
4. **Edit cards expanded by default** for the latest turn (recommended), always, or never?
5. **Quiet steps (item 7):** fold reads and searches into one-line steps, or keep a card per call for
   auditability?
6. **Keys:** `Ctrl+Shift+H` for the agent layout, and defaults for new chat, Chats and focus prompt? Keep
   Enter-sends (recommended) rather than the proposal's Ctrl+Enter?
7. **Scope of the PR:** all of 1–9 as one "agent layout redesign" PR (adl's one-PR-per-feature rule), or the
   small items 1, 2, 6, 8, 9 first while item 3 is designed with the `ToolWindowManager` fix on the
   concurrent-chats branch?

## Built (2026-12-06)

adl took every recommendation above (decisions 1–6 as recommended, all nine items in one PR). What changed
from the plan while building it:

- **Workspace links** use the tool windows' own titles (Project, Commit, Terminal, Test Results, Problems,
  Debug) rather than new names, so they read like the stripe they replace. Counts: changed files (Git
  status), the last test run ("6 ✓", "2 ✗", "…"), problems (LSP). Links for windows this project does not
  have are left out. MCP servers has no tool window and got no link.
- **Esc in a split** was not bound: Esc already stops a turn, closes popups and drives Vim. Going back is
  **Agent: Go to the Chat** (`Ctrl+Shift+J`), the button at the top right of the chat, or a click on the
  status bar's chat line. The `Alt+1…7` link keys were dropped too: those chords open tool windows in
  the IntelliJ keymap. The links are buttons in the Tab order instead.
- **Keys** (all nine keymaps, `Cmd` on a Mac): `Ctrl+Shift+H` View: Agent Layout, `Ctrl+Shift+J` Agent: Go
  to the Chat, `Ctrl+Shift+U` Agent: New Session, `Ctrl+Shift+.` Agent: Toggle Chats List. All four were
  free in every keymap.
- **The chat beside a file** keeps the width the user last gave the docked chat (about 42% by default),
  not a fixed 45% floor.
- **The narrow-chat bug** showed up here too: maximizing in the same pulse as the chrome change left the
  chat narrow. `AgentLayout` turns the chrome first, then maximizes, and pushes the split to its ends again
  after the next layout pass (`ToolWindowManager.reassertMaximized`). The fix in `ToolWindowManager` on the
  concurrent-chats branch should make that second push redundant; it is harmless either way.

### After

| | Light | Dark |
|---|---|---|
| Agent layout, a finished turn | ![](images/harness-view-review-2026-12-06/after-02-agent-layout-chat-light.png) | ![](images/harness-view-review-2026-12-06/after-02-agent-layout-chat-dark.png) |
| A file and the Terminal beside the chat | ![](images/harness-view-review-2026-12-06/after-04-terminal-beside-chat-light.png) | ![](images/harness-view-review-2026-12-06/after-04-terminal-beside-chat-dark.png) |

### In the real app

Editora built from this branch, on a virtual display (Xvfb, 1600×1000), `editora --agent` on a small Maven
project. The Editora Agent talked to a local, scripted stand-in for the model (same wire format as the tests'
`FakeModelServer`), so the turn below is a real one: the agent read two files, searched, and made the edit.

| Launch (`--agent`, after the window was resized) | A finished turn, dark |
|---|---|
| ![](images/harness-view-review-2026-12-06/real-app-launch-light.png) | ![](images/harness-view-review-2026-12-06/real-app-turn-dark.png) |

The real run found six things the headless shots did not. All are fixed in this PR, each with a test:

- the chat stayed narrow after the window was resized
- turning the layout off left the chat as wide as the window
- the open edit card repeated the tool's output under its diff
- the status line said the context twice
- the placeholder wrapped onto a clipped second line in a narrow panel
- the Workspace counts went stale after a turn

Left as is: with the keyboard in the Terminal, `Ctrl+Shift+J` goes to the shell, not to Editora. Getting to the
chat from there takes the chat's button or a click.
