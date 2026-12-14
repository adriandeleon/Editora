# ADE — Agentic Development Environment plan

Status: in progress on the `feat/ade` integration branch, started 2026-12-08. Not in the next release.
Living copy with diagrams: [Claude Doc](https://claude.ai/artifact/NagiBATgnntP9xw1ri1jRr). This file is the
repository's record; when the two differ, update this one in the same pull request as the code.

## Summary

Editora gains a second window profile, the **ADE**: a session-first window where the unit of work is an agent
session, not a file tab. It is modelled on Claude Code Desktop: a sessions sidebar on the left, the session
transcript in the centre, and on-demand side panes (diff, plan, tasks, terminal, files, run/test, problems, PR) on
the right.

The ADE and the IDE are two window kinds in one process over one set of services. Each can run alone, or both
side by side, and either opens the other on the same project or session. The IDE's AI Agent panel and its agent
layout stay as they are; the ADE is an alternative UI, not a replacement.

## Goals

1. A dedicated ADE window designed for sessions: no editor tab strip, no tool-window stripes.
2. Two profiles, linked but independent: IDE only, ADE only, or both, in one JVM sharing settings, LSP, Git, MCP
   and agent services.
3. Links both ways: a file, line, hunk or symbol in the ADE opens the IDE there; the IDE's chat opens in the ADE;
   one session can be shown in both at once.
4. Every tool the agent uses today (MCP tools, LSP, Git, run/test, terminal, review comments, Local History) is
   reachable from ADE panes.
5. Parallel sessions: a worktree per session by default, a status per session (working, waiting on you, done,
   failed), notifications when one needs attention.
6. Every agent Editora speaks to: the Editora Agent, the Claude Code CLI agent and external ACP agents.

**Non-goals:** replacing the IDE agent panel; a second editor (the ADE shows read-only files and diffs, editing
opens the IDE); cloud sessions, remote control, scheduled tasks; a web or Electron UI.

## What we take from other agent UIs

The table covers Claude Code Desktop. [ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md) adds OpenAI
Codex, VS Code's Agents window and JetBrains Air; the items taken from them are placed in the window design, the
milestones and the decisions below. [ade-ux-comparison-round2-2026-12-12.md](ade-ux-comparison-round2-2026-12-12.md)
adds Cursor (now Grok Build), Google Antigravity, Zed with ACP, and Emdash; its twelve ideas await adl.

| Idea | ADE plan |
| --- | --- |
| Sessions sidebar grouped by project, pin, archive, unread | Take, with a status dot per session |
| Session = git worktree | Take; default on for Git projects, shown as a choice in the composer |
| Transcript with collapsible tool calls and inline permission prompts | Take; reuse the agent panel's cells |
| Composer with project, model, permission-mode pickers, attachments | Take; agent, model, approval mode, @-mentions |
| Task list under the message | Take, pinned over the transcript (adl 2026-12-09: two cells, not one box); fed by ACP plan updates |
| Wrap-up box (recap, one question, buttons) | Take, as a wrap-up card that ends the transcript when the turn ends |
| Side panes (diff, plan, tasks, terminal, preview, files) | Adapt: Diff, Plan, Tasks, Terminal, Files, Run/Test, Problems, PR |
| Split view | Take |
| Side sessions reporting back | Side sessions started by the user, nested in the sidebar, with a note back to the parent and its next prompt (S2, 2026-12-11). Planned: subagents shown in the transcript, side sessions started by the agent ([ade-side-sessions.md](ade-side-sessions.md)) |
| PR status, CI watch, Auto-fix | PR pane in M6 through the Forge layer; Auto-fix planned in [ade-autofix.md](ade-autofix.md): a switch per chat, watching its pull request for failed checks, conflicts and review comments, and waking the chat to fix them |
| Desktop notifications | Take; plus dock/tray badge and IDE status bar count |
| Cloud sessions, Remote Control, scheduled tasks | Skip for now |

The deliberate difference: Claude Code Desktop has no editor, so file links leave the app. In Editora every link
opens the IDE window at that spot.

## What exists today

- UI-free and reused as is: `agent/AcpClient` and transports, `AcpAgentRegistry`, the `harness/` Editora Agent
  (`EditoraAgent`, tools, `Compaction`, `SecretRedactor`, `ChatStore`), `claudecli/ClaudeCodeAgent`,
  `ClaudeTranscript`, the `review/` package, Git/diff/terminal/run/forge services.
- The blocker was `ui/AgentCoordinator` (3,319 lines): it held the live session state and built `AgentPanel`,
  assuming one session per window. M1 splits it (below).
- Services are per window today (`LspManager`, `DapManager`, `GitService`, `GitHubService`, run/terminal
  coordinators, `WindowMcpBridge`); a project is "open" only when it has a window. M2 changes that.
- **Reopened decision:** on 2026-12-06 `agent-harness-plan.md` listed "a second shell" under *Not taken*. adl
  reopened it narrowly on 2026-12-08: a session service and per-folder project services only. `MainController`
  stays one per IDE window, and the agent layout stays as the IDE's own agent-first mode.

## Architecture

```
IDE window (exists)  <-- linked -->  ADE window (new)
        \                                /
         Session service + catalog (new, from AgentCoordinator)
                        |  agent tools run through
         Project services (new: one set per folder, ref-counted:
                           LSP, Git, run/test, terminal, windowless McpBridge)
                        |
         App-wide (exists): settings, MCP server + router, agent registry
```

- **Session service.** `AgentSession` owns the ACP client, a `TranscriptModel`, write rules, permissions and
  status. A session has any number of views; permission prompts show in each, and the first answer wins.
- **Project services.** Ref-counted per folder. With no IDE window open, agent tools work through a windowless
  bridge on disk (Local History snapshot before each write). When an IDE window has the file open,
  `McpWindowRouter` sends the edit to the buffer as today.
- **Launch.** `editora` opens the IDE (default). `editora --ade [--project X]` opens the ADE. Setting
  "Start with": IDE / ADE / Both. Window ▸ Open ADE (Ctrl+Alt+A) in the IDE; "Show IDE window" in the ADE.
  `--ade` is forwarded through `SingleInstance`. The app quits when the last window of either kind closes. The
  ADE saves its own state in `ade-state.json`.

## Window design

Three columns: sessions sidebar, transcript (with session header, pinned task list, wrap-up card and composer), one side
pane at a time (Ctrl+Alt+1…9). Status dots: blue working, amber waiting on you, green done, red failed. The visual
design is in [ade-ui-design.md](ade-ui-design.md).

Added from the [UX comparison](ade-ux-comparison-2026-12.md) on 2026-12-08:

- **Sidebar.** The IDE's projects, each with its sessions, under a Needs you group; Ready to merge is a row's glyph
  (decision 8, as [ade-projects.md](ade-projects.md) changed it). One key jumps to the next session waiting on you; after you answer one, focus moves to the next.
- **Session header.** Project, base branch → worktree branch, +N −M, a Review button and the PR state. Clicking the
  branch opens the worktree in the IDE. On a worktree session it holds the ways back: Merge into base, Cherry-pick,
  Push, Open PR.
- **Approval cards.** A scope menu: Once, This session, Always; for a command, a suggested prefix ("commands starting
  with `mvn`"); for an edit, a preview of the change. ↑ ↓ Enter Esc work on the card.
- **Task list and wrap-up card.** The comparison proposed one end-of-transcript box: the live plan while the agent
  works, and the recap with at most one question and two buttons when the turn ends. It was built (PR #2194). On
  2026-12-09 adl chose the design's two cells instead: the task list pinned over the transcript, and a wrap-up card
  as the transcript's last entry ([ade-transcript.md](ade-transcript.md)).
- **Composer.** A visible choice of where the session runs: Project folder or New worktree, plus the base branch,
  remembered per project (decision 3). Alt+Enter sends and keeps focus in the composer.
- **Rewind to here** on a user message: Revert Turn plus Local History, files only.
- **Keyboard.** Ctrl+1…9 jumps to a session, Ctrl+/ lists every key, Show Every Step toggles verbosity.

| Pane | Shows | Opens in the IDE as |
| --- | --- | --- |
| Diff | Session worktree vs its base, per file, review comments, Keep/Undo per hunk | Diff view, or file at line |
| Plan | The agent's plan | — |
| Tasks | Task list history | — |
| Terminal | Terminal in the session's worktree | Terminal tool window |
| Files | Read-only tree and viewer | Editor tab |
| Run / Test | Last run and test results | Run / Test tool windows |
| Problems | Diagnostics for files the session touched | Problems tool window |
| PR | Branch, PR, CI checks, review comments | GitHub/GitLab PR view |

## Sessions: data and storage

`SessionRecord` (pure): `id`, `agentId`, `acpSessionId`, `projectFolder`, `worktreeFolder`, `branch`,
`baseBranch`, `title`, `status` (`IDLE`, `WORKING`, `NEEDS_YOU`, `DONE`, `FAILED`), `model`, `mode`, `pinned`,
`archived`, `unread`, `createdAt`, `updatedAt`, `lastRecap`, `prNumber`, `forge`, `worktreeSnapshot` (the ref saved
when the session's worktree is removed, restored on reopen), `reviewedFiles` (files marked as reviewed in the Diff
pane).

- `sessions/index.json`: all records, no 40-entry cap; archived ones stay until deleted.
- `sessions/<id>.jsonl`: transcript events, redacted with `SecretRedactor` before writing.
- `ade-state.json`: ADE window state.
- A migration imports `agent-sessions.json`; the old file stays readable for a downgrade.
- One `AcpClient` per live session; idle sessions release their agent and resume from the log.
- Worktrees: a cap per project (default 15) that never removes pinned or running sessions; a snapshot ref before a
  worktree is removed. Hand off moves a live session between the project folder and a worktree, both ways (Move
  Chat to Worktree, #2110, plus the reverse).
- The IDE panel's Chats list shows the same catalog.

## Milestones

Each milestone lands as one or more PRs against `feat/ade`.

| Milestone | Scope | Exit criteria | State |
| --- | --- | --- | --- |
| M1a Transcript model | `com.editora.session.TranscriptModel`; panel becomes a view (`AgentPanelView`); shared permissions | Agent tests unchanged and green; one chat in two panels (`AgentTwoViewsFxTest`) | Merged (#2153) |
| M1b Agent session | `AgentSession` out of `AgentCoordinator`: client lifecycle, write rules, N sessions per process | Existing agent tests green; two live sessions in one window (`AgentTwoSessionsFxTest`) | Merged (#2159) |
| M1c Session catalog | `SessionRecord`, `SessionCatalog` (`sessions/index.json`), migration from `agent-sessions.json`. See [subsystems/ai.md](subsystems/ai.md#the-session-catalog) | Migration test; Chats list reads the catalog | Merged (#2161 catalog; Chats list reads it: #2172) |
| M2 Project services | Ref-counted per-folder LSP/Git/run; windowless `McpBridge`; router fallback | A turn completes on a folder with no window; startup A/B unchanged. Design: [ade-m2-project-services.md](ade-m2-project-services.md); 7 decisions taken 2026-12-08 | Steps 1–2 merged (#2169); steps 3–6 merged (#2174: test-run tracker, windowless writer, windowless bridge and router, harness, ADE chats on the folder's services, exit test). Step 7 A/B done 2026-12-08 (no ▲; startup unchanged under Xvfb; results in the M2 doc); a tab-open re-run on 2026-12-09 (7 reps) has no ▲ or ▲? either. Left: startup A/B on an app image |
| M3 ADE window | `AdeController`, `--ade`, Start with, sidebar, transcript, composer, New session dialog, Alpha pill | Sessions created/resumed/archived with only the ADE open; one session live in both windows. Launch half (`--ade`, Start with, empty window, quit rule): [ade-launch.md](ade-launch.md). Sessions half (sidebar, transcript, composer, New session, windowless chats): [ade-sessions.md](ade-sessions.md) | Merged (#2163, #2167) |
| M4 Side panes | Diff, Plan, Tasks, Terminal, Files, Problems, Run/Test; links open the IDE. Pane host, stripe, `tool.ade*` commands, Plan, Tasks, Diff and the folder panes: [ade-side-panes.md](ade-side-panes.md) | A fix-a-bug loop done from the ADE, reviewed in the IDE | Merged: Plan + Tasks (#2177); Diff pane (Keep/Undo per hunk, K/U/Alt+↓↑/Enter) with M5's worktrees (#2189); Terminal, Files, Run / Test and Problems (#2190) |
| M5 Parallel + attention | Worktree per session, status, badges, notifications, split view, wrap-up, idle release, LSP caps ([ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md)). Worktree per session and per-chat change sets: [ade-worktrees.md](ade-worktrees.md) | Five sessions on two projects; memory measured | Worktree per session (New session switch with name and base, remembered per project; failure paths; removal asks first) and per-chat change sets in one PR with the Diff pane; memory measured; LSP caps (heavy-server slots, cold-index queue) merged (#2191); attention, badges and notifications merged (#2206); split view (`Ctrl+Alt+\`) and idle release (10-minute delay, cap of 6 live external agents) merged (#2207) ([ade-sessions.md](ade-sessions.md)) |
| Mode and model pickers | The composer's model and mode chips (live, per chat, disabled with a reason, Auto marked), `agent.selectMode` / `agent.selectModel` / `ade.cycleMode` in the ADE, New session's Model and Mode remembered per agent and applied before the first prompt, kept in the record across a relaunch ([ade-sessions.md](ade-sessions.md#mode-and-model)) | An Auto session's first turn asks nothing; a mode survives a relaunch; `AdeModePickerFxTest` | PR against `feat/ade` (this one) |
| M6 Ship | PR pane, user guide, [`docs/subsystems/ade.md`](subsystems/ade.md), ADR superseding "no second shell" ([0023](decisions/0023-ade-window-profile.md)), translations, website | Pauta audit clean; Linux/macOS/Windows smoke green | Merged: ADR and subsystem doc (#2187); PR pane with Open PR, the PR and checks banner and archive on merge (#2200, [ade-side-panes.md](ade-side-panes.md#the-pr-pane)); user guide (#2198). Pauta audit and Linux and Windows smoke run 2026-12-09; their fixes in #2204, #2205, #2206, #2207, #2219, #2232, #2243 and, after the `AdeSessions` split (#2244), the post-split PR. Left: macOS smoke, translations (native review) and website |
| Projects in the sidebar | The IDE's projects as the sidebar's tree, sessions under each, Needs you on top, All projects, Other folders with Add as Project; New session's Project combo; "N in ADE" and Open ADE on the window's project; By status dropped ([ade-projects.md](ade-projects.md)) | A project with no chats shows and starts a session; a rename seen at once; 50 projects / 500 chats within a frame | PR against `feat/ade` (2026-12-10) |
| Browser pane | A Preview pane showing the chat's app, driven by the agent through Editora's MCP browser tools; the user's Chromium over CDP, Firefox later over WebDriver BiDi ([ade-browser.md](ade-browser.md)) | Plan reviewed; D1–D6 taken 2026-12-10; B1: headless Chrome opens a local page and reads its title, the process ends with the app, memory measured | Plan (#2267); B1, the engine and the process: PR against `feat/ade` (2026-12-10). B2–B6 to come |
| Plan usage limits | The Claude plan's session and weekly limits at the sidebar's foot, as Claude Code Desktop shows them, from the CLI's `rate_limit_event` (no request of Editora's own); a warning over the composer near and at a limit ([ade-plan-usage.md](ade-plan-usage.md)) | Recorded event parsed; footer, rows and warning in `AdePlanUsageFxTest` | PR against `feat/ade` (2026-12-11) |
| Auto-fix (plan) | While a chat's switch is on, Editora watches its pull request (failed checks, merge conflicts, new review comments from writers) and wakes the chat with a structured event to fix, verify, commit and push; merges the base, never rebases, force-pushes or merges; capped per hour, stops on repeated failure, runs in the chat's own mode ([ade-autofix.md](ade-autofix.md)) | Plan reviewed; D1–D15 taken by adl | Plan (PR against `feat/ade`, 2026-12-11), nothing built; AF1–AF4 to come |
| Side sessions and subagents (plan) | An agent's subagents as ACP child sessions, folded cards in the transcript; side sessions started from a chat by the user or the agent (`start_session`, `send_to_session`, `list_sessions`), each in its own worktree, nested under its parent, with a note back when its turn ends ([ade-side-sessions.md](ade-side-sessions.md)) | Plan reviewed; D1–D11 taken by adl | Plan (PR against `feat/ade`, 2026-12-10); A1, the subagents' model and plumbing, and S1, the catalog's links (schema 2), built 2026-12-11; S2, side sessions started by the user, built 2026-12-11 |

Added from the [UX comparison](ade-ux-comparison-2026-12.md) on 2026-12-08 (item numbers are its ranks):

- **M3 follow-ups** (M3 merged before the comparison): items 1 (lifecycle groups; #2206), 5 (session header;
  #2204), 6 (approval card scope menu; #2193), 8 (end-of-transcript box: #2194, split back into a
  pinned task list and a wrap-up card on 2026-12-09, [ade-transcript.md](ade-transcript.md); its recap buttons stay
  M5's) and 16 (keyboard: the design's chords in every keymap, Ctrl+1…9, Ctrl+/; #2206), all merged into
  `feat/ade`.
- **Dogfood check:** two weeks of daily use of the ADE, then a comparison with the IDE's agent layout. The comparison
  asked for it before M4; M4 had started, so it gates M6.
- **M4:** items 3 (Diff pane scope switch reusing `ReviewScopeBar`, Mark as reviewed; #2199), 4 (local ways
  back: Merge, Cherry-pick, Push; #2204), 7 (send all review comments with one key; #2199), 9
  (plan card actions: Implement, Approve only, Reject, Open plan; #2194) and 12 (Rewind to here; #2205), all merged.
- **M5:** items 2 (next session needing you, auto-advance; #2206), 8 (recap buttons; #2205), 10 (Hand off;
  #2204), 11 (worktree cap and snapshots; #2199), 13
  (notification toggles: off, when not viewing, always; #2206) and 14 (keep the machine awake: the hook in
  #2206; the OS calls, a logind inhibitor lock, an IOKit assertion and `SetThreadExecutionState`, in
  `power/SleepInhibitor`, #2225), all merged.
- **M6:** items 4 (Open PR) and 15 (PR and checks banner; Fix checks drafts a message and does not send it), and
  auto-archive when a session's PR merges. Merged with the PR pane (#2200).

Later: Auto-fix on CI failure, conflicts and review comments (planned in [ade-autofix.md](ade-autofix.md)), side
sessions (planned in [ade-side-sessions.md](ade-side-sessions.md)), a browser preview pane, plugin-contributed ADE
panes (additive API level, gated on `apiVersion`). Which of the IDE's tools come to the ADE next, and in what
shape, is planned in [ade-ide-tools.md](ade-ide-tools.md) (T1–T10; adl took decisions D1–D9 as recommended on
2026-12-13). Debugging from the ADE, with a per-folder debugger and its own Debug pane, is designed in
[ade-debugger.md](ade-debugger.md) (T1 of the IDE tools plan; adl took its 12 decisions on
2026-12-13). What a developer wants from the ADE as a whole, and the items that close the gaps, is planned in
[ade-harness-wants.md](ade-harness-wants.md).

## Branches and pull requests

- `feat/ade` was cut from `master` on 2026-12-08. Every milestone branch (`feat/ade-m1-session-service`, …) opens
  its PR against `feat/ade`, never `master`.
- `master` is merged into `feat/ade` regularly. `feat/ade` merges into `master` in one PR when the feature is
  done, after the next release.
- The usual rules hold on each PR: a regression test per fix, guard tests before push, perf A/B for hot paths.

## Risks

| Risk | Mitigation |
| --- | --- |
| M1 breaks the IDE agent panel | No behaviour change in M1; existing tests first; two-view tests |
| One language server per worktree (jdtls is heavy) | Start on demand, idle shutdown, cap on concurrent heavy servers |
| Windowless disk edit races a dirty IDE buffer | Router prefers the window showing the file; `ServedText`; file watcher reload |
| ADE slows IDE startup | ADE classes load only when its window opens; startup A/B per milestone |
| Long transcripts | Virtualized list; old turns collapse |
| Two answers to one permission | The session owns the request; first answer wins |
| Many agent processes | Idle release; cap on live external agents |

## Decisions (adl, 2026-12-08)

1. Reopen "no second shell" narrowly: session service and per-folder project services only.
2. Name "ADE"; flag `--ade`.
3. New sessions on a Git project get a worktree on `agent/<name>` by default.
4. "Start with" defaults to IDE.
5. With no IDE window, edits go to disk with Local History snapshots first.
6. Milestone PRs go against `feat/ade`; it merges into `master` after the next release.
7. The IDE panel's Chats list shows the same session catalog.
8. Sidebar lifecycle groups (2026-12-08, from the UX comparison): keep the status enum and derive "Ready to merge"
   from `DONE` plus unmerged commits. Sorted by status, the sidebar groups sessions as Needs you, Working, Ready to
   merge and Done; otherwise by project. Project is the default (adl, 2026-12-09); status is one click away.
   **Updated 2026-12-10** ([ade-projects.md](ade-projects.md), its decision 3): the status grouping went. The sidebar
   is the IDE's projects with a Needs you group on top, and Ready to merge shows as the row's glyph.

The [UX comparison](ade-ux-comparison-2026-12.md) reversed none of 1–7 and sharpened four:

- **1:** JetBrains withdrew its standalone Air app for an in-IDE workspace, while VS Code added a separate Agents
  window over shared sessions. The ADE takes VS Code's shape and keeps what made it work: sessions shared with the
  IDE, and the IDE's diff and inspections one click away. The dogfood check above tests it.
- **3:** the worktree default stays, but it is a visible choice in the composer, remembered per project. No other
  product forces worktrees, and Hand off makes the first choice cheap to change.
- **5:** Air's sessions on projects with no window lose code search, inspections and debugging; M2's exit already
  requires diagnostics after an edit with no IDE window open.
- **7:** VS Code's Open in Editor and Open in Agents Window over one session list confirm it.

## Companion documents

- [ade-ui-design.md](ade-ui-design.md) — visual design of the ADE window (UI Kit tokens, all states).
- [ade-m2-project-services.md](ade-m2-project-services.md) — M2 design: per-folder services, windowless bridge.
- [ade-launch.md](ade-launch.md) — M3 launch half: `--ade`, Start with, `ade-state.json`, the quit rule.
- [ade-sessions.md](ade-sessions.md) — M3 sessions half: sidebar, composer, New session, chats with no IDE window.
- [ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md) — language-server memory for parallel worktrees.
- [ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md) — Claude Code Desktop, Codex, VS Code Copilot,
  JetBrains Air compared with this plan.
- [ade-ux-comparison-round2-2026-12-12.md](ade-ux-comparison-round2-2026-12-12.md) — round 2: Cursor, Antigravity,
  Zed and ACP, Emdash; twelve ideas and the ACP v2 impact.
- [subsystems/ai.md](subsystems/ai.md#the-transcript-model) — the transcript model as built.
- [ade-transcript.md](ade-transcript.md) — the ADE window's transcript component (`AdeTranscript`) as built.
- [agent-message-hover.md](agent-message-hover.md) — the hover row under each prompt and reply (time, Copy, Edit,
  Rewind, New Tab), in the ADE and the AI Agent panel, and the message times behind it.
- [ade-side-panes.md](ade-side-panes.md) — M4: the side pane host, the stripe, the `tool.ade*` commands, and the
  Plan, Tasks, Diff, Terminal, Files, Run / Test and Problems panes.
- [ade-history.md](ade-history.md) — the History pane (every prompt and artifact, This Session or All Sessions) and
  Previous / Next Prompt in the transcript.
- [ade-worktrees.md](ade-worktrees.md) — M5: a worktree per session (making, failure paths, removal) and each chat's
  own turn change sets.
- [ade-projects.md](ade-projects.md) — plan: the IDE's projects as the sidebar's tree, sessions under each project,
  New session from a project; decisions taken 2026-12-10.
- [ade-side-sessions.md](ade-side-sessions.md) — plan: an agent's subagents in the transcript, and side sessions
  started from a chat that nest under it and report back; decisions D1–D11 for adl.
- [ade-plan-usage.md](ade-plan-usage.md) — the Claude plan's usage limits at the sidebar's foot, from the CLI's
  `rate_limit_event`, and the composer's warning.
- [ade-autofix.md](ade-autofix.md) — plan: Auto-fix for a chat's pull request (the watch, its events and API budget,
  the wake path, safety and caps, the UI); decisions D1–D15 for adl.
- [ade-smoke-2026-12.md](ade-smoke-2026-12.md) — the first Linux / Windows smoke test of the ADE (toward M6's
  "smoke green"): results per platform, the fixes, and the open findings.
- [ade-smoke-windows-2026-12-11.md](ade-smoke-windows-2026-12-11.md) — the Windows check of the 2026-12-10 work (the
  Running section, the projects sidebar, the pickers, split view, launch and quit) and the ADE tests on Windows.
- [ade-full-review-2026-12-10.md](ade-full-review-2026-12-10.md) — full review at `98617fa82`: a feature matrix
  against Claude Code Desktop, Codex, VS Code Copilot, JetBrains AI Assistant / Junie and Air, a UX walk with
  screenshots, a code review, and a fix plan in PR-sized batches.
- [ade-recheck-linux-2026-12-11.md](ade-recheck-linux-2026-12-11.md) — the live re-check on Linux of everything
  merged 2026-12-10/11 (#2252–#2281): a result per check, the small fixes it led to, and the questions left for adl.
- [ade-uiux-review-2026-12-11.md](ade-uiux-review-2026-12-11.md) — UI/UX feature review at `133b4c41e`: a walk of the
  real app with screenshots, two code reads of the UI (chat surfaces; window, sidebar and panes), the feature matrix
  refreshed, seven decisions for adl and a fix plan in batches F1–F9.
- [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md) — what Claude Code Desktop has that the ADE lacks, at
  `5146f5833`: gaps G1–G20 beyond the UI/UX review's matrix, decisions taken while adl was away, and the fix batches.
- [ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md) — UI/UX redesign: twelve proposals
  (P1–P12) in four phases — visual system, decision dock, one header, turns, composer card, start screen, sidebar
  rows, side pane, review mode, Ctrl+K, liveness, density; decisions D1–D6 accepted 2026-12-12.
- [ade-acp-v2.md](ade-acp-v2.md) — plan: ACP v2 in Editora (no client `fs/*`, turn state, config options); how
  agent edits keep their before-write copy, steps V0–V4, decisions D1–D8 accepted; V0 inventory done.
- [ade-remote.md](ade-remote.md) — plan: ADE sessions on SSH, WSL and container folders (gap G8): agents on the target,
  MCP over a reverse forward, worktrees and panes on the host; decisions for adl, nothing built.

The companion files arrive in their own PRs against `feat/ade`; a link resolves once that PR merges.
