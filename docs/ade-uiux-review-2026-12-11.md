# ADE UI/UX feature review, 2026-12-11

Reviewed `origin/feat/ade` at **`133b4c41e`** (Merge PR #2334, the chat message hover row). That is 70 merges after the
[full review of 2026-12-10](ade-full-review-2026-12-10.md) (`98617fa82`): browser pane B1–B4, side sessions S1–S3,
subagents A1–A2, the Running section, syntax colours, sidebar indicators, plan usage, Auto-fix AF1, the hover row and
the B1–B18 fix pass. This review is about what a user sees and does; it fixes nothing.

It has four parts:

1. a walk of the real app (Linux, Xvfb, the stand-in agent), section 3;
2. two code reads of the UI, one of the chat surfaces (transcript, composer, cards, side sessions) and one of the
   window, sidebar, header, dialog and side panes, section 4;
3. the feature matrix against Claude Code Desktop, Codex, VS Code, JetBrains AI Assistant + Junie and JetBrains Air,
   refreshed, section 2;
4. a fix plan, section 5.

Findings closed by earlier reviews are not repeated: [ade-full-review-2026-12-10.md](ade-full-review-2026-12-10.md)
(U1–U17), [ade-recheck-linux-2026-12-11.md](ade-recheck-linux-2026-12-11.md),
[ade-smoke-windows-2026-12-11.md](ade-smoke-windows-2026-12-11.md),
[ade-master-readiness-2026-12-11.md](ade-master-readiness-2026-12-11.md) and the
[Pauta audit](ade-pauta-audit-2026-12.md). An old finding that is only partly fixed is marked **still open**.

**Ids.** V = seen in the walk; C = chat surfaces; W = window, sidebar, header, dialog and panes. **✓ live** marks a
code finding the walk reproduced. Paths are under `src/main/java/com/editora/`; `messages:N` is line N of
`src/main/resources/com/editora/i18n/messages.properties`.

**Severity.** High: blocks or misleads a common flow. Medium: friction in a common flow, or a broken rare flow.
Low: polish.

## 1. Summary

The ADE has grown a lot in a day and its core loop still holds: start a session in a worktree, watch the turn, answer
permissions and plans from the keyboard, review hunk by hunk, take the work back. The new pieces work in the walk:
the hover row, the queue, @-mentions with symbols, the agent's / commands, the context meter, subagent cards with
their own permission cards, the plan card with the Plan pane, the nine side panes.

What hurts now is not missing features but **keyboard and focus traps**, and **names**. After **Start** with a first
prompt the focus stays on the sidebar's New session button, so the next thing typed can open the dialog again and
Enter starts a second, empty session in a new worktree; it happened during this walk (V1). Backspace in the sidebar
archives a session (W10), Show archived hides the sessions waiting on you (W9), closing the split view can drop the
session you were in (V2), and Ctrl+F does nothing from the composer (W6). The same command has two names in the menu
and the palette, "chat" and "session" mean the same thing, and "plan", "task list" and "session" each mean two or
three things (W1, W2, W14, W19).

Against the other products (section 2) the ADE closed most of yesterday's gaps: composer parity, the queue, the
context meter, find and search, projects, subagents, side sessions and the browser pane. The gaps that remain are
merge and Auto-fix in the ADE, a rewind that also rewinds the agent's conversation, steering a turn without stopping
it, an effort level for the Claude Code CLI, and forking a session into a side session.

| Part | High | Medium | Low |
|---|---|---|---|
| Walk (V) | 1 | 1 | 9 |
| Chat surfaces (C) | — | 8 | 20 |
| Window, sidebar, header, dialog, panes (W) | — | 13 | 16 |
| **Total** | **1** | **22** | **45** |

Duplicates between the two code reads are merged: C8 into W6, C23 into W19 and W14, C27 into W2.

### Top 10 actions

1. **Focus the composer after Start (V1).** One line in `AdeChatLifecycle.startIn`. Half a day with its test.
2. **Defuse the sidebar and split traps (W10, W9, V2).** Backspace edits the filter, Show archived keeps Needs you,
   closing the split keeps the side that shows a session.
3. **Find from anywhere (W6).** Bind the keymap's find to Find in Transcript and its search-in-files to Search
   Sessions, so Ctrl+F and Ctrl+Shift+F work from the composer and show in the menus.
4. **Stop means stop (C14, decision 1).** Stop pauses the queue instead of sending the next prompt at once.
5. **One naming pass (W1, W2, W3, W14, W19, C16, C6, C28).** The palette takes the menus' titles; one word for a
   session; "plan" only for plan mode; "5-hour limit" for Claude's window. One sweep of the 11 catalogs and the guide.
6. **Hand work to the agent from the panes (W24, C4).** "Ask the agent" on a failed test, a problem and a failed check;
   file links in the transcript open the Diff pane, not the IDE.
7. **Long content (C1, C2, C5, V3).** Fold long prompts, a "↓ Latest" pill when scrolled up, cap a turn's file links,
   and keep the queue's buttons whole.
8. **Attention and settings without an IDE window (W5, W4, W7).** A waiting count in the header, notifications that
   open the session, the ADE's own settings and a Help menu in the ADE.
9. **Review and merge (W16, W22, W23).** An editable commit message, folders in the Diff pane's file rows, file-level
   Keep and Undo.
10. **Agent-written buttons (C22, decision 7).** Show what a recap button sends; put a long reply in the composer.

### Decisions (confirmed by adl, 2026-12-12)

adl confirmed all seven decisions as the fix pass took them, which is the recommendation in each case. For decision 4,
Tasks merged into Plan (decision 3), so the stripe and the `Ctrl+Alt+1…8` chords now follow one order: Diff, Plan,
Terminal, Files, Run, Problems, PR, Preview, in all nine keymaps. `tool.adeTasks` stays as an alias that opens Plan.
The fix PRs were #2342, #2343, #2344, #2345, #2347, #2348 and #2360.

1. **Stop with prompts queued (C14).** Today Stop ends the turn and the queue sends the next prompt at once (seen in
   the walk, shot 06). Recommendation: Stop pauses the queue, the rows stay with "Queue paused", and **Send now** goes
   on; Claude Code puts queued messages back in the input when you interrupt.
2. **One word (W2).** "Session" or "chat" in the ADE? The sidebar, header, menus and dialogs say session; the panes,
   side-session strings and the guide say chat. Recommendation: **session** in the ADE, and the guide says once that
   a session is the ADE's name for an agent chat.
3. **Plan and Tasks panes (W19).** Merge them into one Plan pane (the plan to approve, the current task list, earlier
   task lists folded)? That frees a stripe button and `Ctrl+Alt+3`. Recommendation: merge.
4. **Stripe order (W20).** The stripe shows Preview seventh, but Preview is `Ctrl+Alt+9`. Move Preview to the end of
   the stripe (recommended), or renumber Problems, PR and Preview in all nine keymaps?
5. **Show archived (W9).** A two-way Active / Archived switch at the top of the sidebar that keeps Needs you shown
   (recommended), or archived sessions shown muted under their projects?
6. **Settings in the ADE (W4).** The guide puts Settings in "What needs an IDE window". Should the ADE get **View ▸
   Settings…** (opening the Settings window on AI Agent → ADE sessions) and `ade.changeSetting` in its palette?
   Recommendation: yes; notifications and auto-advance are the ADE's own settings.
7. **Recap buttons (C22).** When the text a recap button sends differs from its label, show it as a tooltip and put it
   in the composer for Enter, instead of sending at once? Recommendation: yes.

## 2. Features

The matrix of [ade-full-review-2026-12-10.md](ade-full-review-2026-12-10.md) section 2, refreshed at `133b4c41e`.
The ADE side was checked against the PRs, the CHANGELOG, `docs/ade-plan.md` and the code, and, where the walk reached
it, in the app. The other products were checked in their public docs and changelogs on 2026-12-11; none was installed
or driven. ✅ means a user can do it in the ADE today, on `feat/ade` (nothing here is on master yet).

**Since 2026-12-10** the composer reached parity (mentions, attachments, `/`, history, queue, context meter: #2262),
sessions are logged and searchable (#2261), plans have one card (#2263), and the browser pane (#2278–#2336), subagents
and side sessions (#2287–#2311), running apps (#2270) and plan usage (#2335) are new. Row 13 was wrong before: ADE
sessions got no MCP server until #2275. Row 19's `Ctrl+F` works only with the focus in the transcript (W6).

**Key:**
- ✅ has it
- ◐ partial
- ✗ missing
- n/a not applicable (an ADE non-goal)
- ? unknown from the public docs
- **Δ** marks a row that changed since 2026-12-10. It gives the PR (ADE) or URL (other product) behind the change.
  "fix" means the old cell was wrong.

**Products:**
- **CCD:** Claude Code Desktop, the Code tab.
- **Codex:** the Codex app, now presented inside the ChatGPT desktop app.
- **VS Code:** Copilot Chat, agent mode, the Agents window and agent sessions (1.150).
- **JB AIA:** JetBrains AI Assistant and Junie in the IDE.
- **Air:** JetBrains Air. Its docs now cover Air in IDEs, Teams and Mobile, with no standalone desktop app, so this
  column is rated as Air in IDEs.

### Matrix

| # | Feature | Editora ADE | CCD | Codex | VS Code | JB AIA | Air | ADE notes | Δ |
|---|---|---|---|---|---|---|---|---|---|
| 1 | Parallel sessions | ✅ | ✅ | ✅ | ✅ | ◐ | ✅ | Sessions sidebar; split view of two; at most 6 external agents live at once. Each sidebar row now ends in the PR's state icon and a state dot (unread, working, waiting on you, failed), with "…" on hover | ADE #2286 |
| 2 | Worktree per session | ✅ | ✅ | ✅ | ✅ | ✗ | ✅ | Trust is asked once per project, not per worktree (U6). In-flight guard, named snapshots, ignored files named at removal, bare repos | ADE #2260 |
| 3 | Projects and grouping | ✅ | ✅ | ✅ | ✅ | ◐ | ✅ | The IDE's projects are the sidebar's tree: Needs you on top, All projects, Other folders. New session has a Project combo, and the IDE shows "N in ADE". Side sessions nest under their parent | ADE #2255, #2258, #2298; Codex "Collapse all projects" (26.1209) |
| 4 | Permission modes | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | A mode the agent does not list shows as "Agent mode (default)", not its raw id (U13 fixed) | ADE #2262 |
| 5 | Model and effort | ◐ | ✅ | ✅ | ✅ | ✅ | ✅ | Model chip, plus an **effort chip** when the agent offers an ACP `thought_level` option. Neither the Claude Code CLI wrapper (it offers model and mode only, `ClaudeCodeAgent.addConfigOptions`) nor the Editora Agent offers one, so most users never see the chip | ADE #2262 |
| 6 | Plan mode and approval | ✅ | ✅ | ◐ | ✅ | ✅ | ◐ | **One plan card** in the transcript: the plan as Markdown, then Implement, Approve only, Reject and Open plan, with the agent's own options under More. It survives idle release, and a rejected plan does not come back | ADE #2263 |
| 7 | Approval scopes and rules | ✅ | ✅ | ✅ | ✅ | ✅ | ◐ | Adds **Reject with a reason…**; answered cards fold to one line. A subagent's request names the subagent | ADE #2263, #2288 |
| 8 | Diff review | ✅ | ◐ | ✅ | ✅ | ◐ | ◐ | Syntax colours in the Diff pane hunks, edit/write cards, permission cards and replies, including blocks still streaming | ADE #2273 |
| 9 | PR and CI | ◐ | ✅ | ✅ | ✅ | ◐ | ◐ | Unchanged for the user: Open PR, checks banner, Fix checks as a draft prompt, archive on merge. New: the PR's state on the sidebar row. Auto-fix AF1 (the forge poll and event logic) is merged, but it has **no UI and no caller**. Merge and auto-merge are still not in the ADE | ADE #2286, #2332 (backend only); Codex: Create PR button and PR pane confirmed ([gitlab](https://learn.chatgpt.com/docs/third-party/gitlab.md), [use-chatgpt](https://learn.chatgpt.com/docs/use-chatgpt.md)) |
| 10 | Checkpoints, rewind, undo | ◐ | ✅ | ◐ | ✅ | ✅ | ✗ | **Rewind and Edit** on a prompt's hover row. A partial rewind now says what was and was not put back. The agent's context is still not rewound: the agent is only told what was put back | ADE #2263, #2260, #2334 |
| 11 | Attachments and @-mentions | ✅ | ◐ | ◐ | ✅ | ✅ | ✅ | `@` for the folder's files, symbols and Git changes (an on-demand walk that honours `.gitignore`). Attachments by picker, paste or drop now reach the agent | ADE #2262 |
| 12 | Slash commands | ✅ | ✅ | ✅ | ✅ | ✅ | ◐ | `/` lists the agent's own commands (ACP `available_commands_update`). The IDE panel's own commands are left out | ADE #2262; Air ◐ confirmed ([commands](https://www.jetbrains.com/help/air/commands.html.md)) |
| 13 | MCP servers and tools | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | **fix:** before #2275, ADE chats were offered no MCP server at all. Now every external agent gets Editora's tools, which work with no IDE window open. MCP and "prefer Editora's tools" can be switched on from the ADE palette or the first-run card. ADE chats also get the `browser_*` tools and `start_session`, `send_to_session` and `list_sessions` | ADE #2275, #2305, #2311, #2321 |
| 14 | Hooks | n/a | ✅ | ✅ | ✅ | ? | ◐ | Unchanged. JB: hooks are documented for the Junie CLI only | — |
| 15 | Skills and instructions | ◐ | ✅ | ✅ | ✅ | ✅ | ✅ | Unchanged. The agent's skills show only as its `/` commands; there is no management UI | — |
| 16 | Background and cloud tasks | n/a | ✅ | ✅ | ✅ | ◐ | ✅ | Unchanged. A background subagent's permission request now outlives its turn | — |
| 17 | Remote control, mobile | n/a | ✅ | ✅ | ✅ exp. | ✗ | ✅ | Non-goal | — |
| 18 | Notifications | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Plus the row dots; a waiting side session is lifted into Needs you | ADE #2286, #2298 |
| 19 | Search across sessions, find | ✅ | ✅ | ✅ | ✅ | ◐ | ✅ | **Find in Transcript** (Ctrl+F), including closed chats. **Search Sessions…** does full-text search over every chat's log, archived ones included. A closed chat reads read-only from `sessions/<id>.jsonl` without starting its agent | ADE #2261 |
| 20 | Terminal | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | The chat chords reach the window from the Terminal pane (U8 fixed) | ADE #2263, #2295 |
| 21 | Preview and browser | ✅ | ✅ | ✅ | ✅ | ✗ | ◐ | **Preview pane:** the chat's own tab in your Chromium-family browser, on its own profile, shown live. It has an address row, sizes, and the running apps' ports as buttons. **Agent tools:** open, read (an accessibility tree with refs), find, click, type, key, screenshot, console and network. A user Stop takes over. The **Console strip** shows errors and failed requests, with a count on the stripe button. **Limit:** until B5, the agent may open only loopback addresses, files in the chat's folder and sites the user opened. Firefox is still to come | ADE #2278, #2289, #2317, #2321, #2336 |
| 22 | Memory and context meter | ✅ | ✅ | ◐ | ✅ | ✅ | ✅ | A context meter beside Send turns amber at 80 % and red at 95 %; its tooltip gives the tokens | ADE #2262; JB AIA: Junie shows % and tokens ([junie](https://www.jetbrains.com/help/ai-assistant/junie-agent.html)); Air: indicator with token count ([interact](https://www.jetbrains.com/help/air/air-in-ides-interact-with-the-agent.html)) |
| 23 | Cost and usage | ✅ | ◐ | ◐ | ✅ | ✅ | ✅ | The session's cost is in the meter's tooltip. **Plan usage limits** (session and week, with reset times) sit at the sidebar's foot, read from the CLI's `rate_limit_event`; the composer warns near and at a limit. Claude plans only; nothing shows until a Claude Code answer arrives; not saved across restarts | ADE #2262, #2335 |
| 24 | Keyboard-only use, rebinding | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Alt+↑ and Alt+↓ walk the cards; the Menu key and Shift+F10 open a card's menu (T11) | ADE #2263; Codex shortcuts confirmed ([commands](https://learn.chatgpt.com/docs/reference/commands.md)) |
| 25 | Accessibility | ◐ | ◐ | ◐ | ✅ | ? | ? | New controls are named (subagent card, sidebar dots, console rows). Still not tried with a screen reader | ADE #2301, #2286, #2336; VS Code "?" removed ([agents-window-configuration](https://code.visualstudio.com/docs/agents/run/agents-window-configuration), [1.150](https://code.visualstudio.com/updates/v1_150)) |
| 26 | Subagents, side sessions | ✅ | ✅ | ✅ | ✅ | ? | ◐ | **Subagents:** a folded card per subagent, which opens to its steps and has Stop; through the Claude Code CLI, or any ACP agent that sends `subagent_update`. **Side sessions:** started by the user (New Side Session…) or by the agent (`start_session`, after a card asks), each in its own worktree and nested under the parent. A note goes back to the parent, and an idle parent is woken. **Fork context:** not built (refused) | ADE #2287, #2288, #2298, #2301, #2311; VS Code confirmed ([subagents](https://code.visualstudio.com/docs/agents/run/subagents)); Air ◐ child sessions ([manage](https://www.jetbrains.com/help/air/air-in-ides-manage-sessions.html)) |
| 27 | Prompt queue and steering | ✅ | ✅ | ✅ | ✅ | ? | ✅ | While a turn runs, Send queues; each row has Send now, Edit and Remove. **Send now is stop-and-send:** ACP cannot add a prompt to a running turn. The queue is not stored | ADE #2262; Codex 26.1209 failed steer goes back to the queue ([changelog](https://learn.chatgpt.com/docs/changelog?type=codex-app)) |
| 28 | Export and share | ◐ | ◐ | ◐ | ◐ | ◐ | ◐ | Copy per card and per message (hover row). Every chat has a JSONL log on disk, with secrets redacted. There is **no Export or Share command** | ADE #2261, #2334; VS Code "Chat: Export Chat" to JSON ([manage-sessions](https://code.visualstudio.com/docs/agents/run/sessions/manage-sessions)) |
| 29 | Real IDE one click away | ✅ | ✗ | ◐ | ✅ | ✅ | ✅ | **Show IDE Window** opens the shown chat's worktree; new **Show IDE Window on the Project**. The window title follows the chat | ADE #2264 |
| 30 | Any ACP agent | ✅ | ✗ | ✗ | ◐ | ✅ | ✅ | Unchanged | — |
| 31 | Running apps (new row) | ✅ | ◐ | ? | ? | ? | ? | **Run pane → Running:** processes listening on a port from the chat's folder, plus the IDE's Run consoles, each saying who started it (agent, IDE, outside). Open, Log and Stop; Stop asks first and only ever ends the process it listed. **CCD:** its preview starts and stops the dev servers in its launch config, with no list of every process (desktop docs, preview section; not re-fetched) | ADE #2270, #2300, #2302, #2318 (new row) |
| 32 | Message hover row (new row) | ✅ | ✅ | ? | ? | ? | ? | Under each prompt and reply: its time, Copy, Edit in prompt box, and ↶ Rewind on prompts. Modelled on CCD's | ADE #2334 (new row) |

### Ranked gaps: what users of the other products have that the ADE lacks

1. **Merge, auto-merge and Auto-fix in the ADE (row 9).** CCD has Auto-fix and Merge when ready, and VS Code's agent
   merge fixes failed required checks. This is the hands-off end of every agent loop. AF1's backend is merged; AF2 to
   AF4 (the switch, the watcher, the wake) are not.
2. **Rewind that restores the agent's conversation (row 10).** CCD's rewind and VS Code's Restore Checkpoint restore
   both files and chat. Today an ADE rewind leaves the agent remembering the undone turns, so the next prompt has to
   argue with them.
3. **True mid-turn steering (row 27).** CCD, Codex and VS Code take a correction without stopping the run. The ADE's
   Send now cancels the turn, which loses in-flight work. It needs ACP support or a CLI-wrapper path.
4. **Effort level for the agents people actually use (row 5).** CCD (Cmd+Shift+E), Codex (slider) and Air (slider)
   all have one. The ADE's chip exists, but the Claude Code CLI wrapper and the Editora Agent offer no
   `thought_level` option, so it never shows. Small to close: add the option in `ClaudeCodeAgent`.
5. **Fork a chat into a side session (row 26).** VS Code nests forked sessions, and Codex has forks. The ADE refuses
   `context: fork`, so a side session starts blind and needs a hand-written brief.
6. **Export and share (row 28).** VS Code exports JSON, and Codex shares a read-only link (macOS). The ADE's log
   already exists and is redacted, so an Export command is cheap.
7. **The agent's browser on real sites (row 21, B5).** CCD's Browser pane takes external sites. The ADE's agent is
   held to loopback until B5's site rule and permission cards land, which blocks "check the staging site" tasks.
8. **Skills and custom-agent management (row 15).** Every other product lists and edits skills or agents in its UI.
   The ADE shows them only as `/` commands.
9. **Screen-reader-verified accessibility (row 25).** VS Code documents Accessible View and screen reader
   verbosity for agents. The ADE names its controls but has never been run with a reader.
10. **Usage and limits beyond Claude plans, kept across restarts (row 23).** Air shows credits, and VS Code shows
    usage. The ADE's plan meter is Claude-only and empty until the first answer after launch.

**Still non-goals**, so not ranked: cloud and background tasks, remote control and mobile (rows 16 and 17), which
CCD, Codex, VS Code and Air all have.

**Gaps closed since 2026-12-10** (the old ranked list, items 1 to 6 and the subagents and browser part of 8):
composer parity, the queue, the context meter and cost, find and search, the plan card, projects, subagents and side
sessions, and the browser preview.

### Where the ADE is ahead of everyone

"Ahead" means no other product's public docs describe the feature. That is not proof the feature is absent.

- **Hunk-level review on Local History.** Keep and Undo per hunk, with Local History under every write; four diff
  scopes, including Since review with Mark as reviewed. Rewind restores files edited since from Local History.
- **Ways back that cannot land unseen work.** Merge, squash, cherry-pick and push compare the branch head and the
  uncommitted state against what the question showed, and refuse if either changed. They are refused while a turn
  runs. Worktrees are snapshotted to `refs/editora/snapshots` before removal (#2260).
- **Side sessions that report back.** The parent gets a note card with state, branch, +N −M, Open Beside and Review
  Changes. The parent's agent receives the reports marked as data and is woken when idle (at most 5 times in a row).
  Agent-started side sessions need a permission card and cannot exceed the parent's mode (#2298, #2311). CCD, Codex
  and VS Code side chats are documented without a report-back note.
- **Running apps with provenance and a safe Stop.** Every process listening from the chat's folder, marked as the
  agent's, the IDE's or outside, with its Log. Stop ends only the listed process, and never Editora (#2270, #2302).
- **A browser pane built around the agent's trust boundary.** Page text reaches the agent marked as data; password
  fields are refused; auth headers and cookies are never stored; Stop hands control back to the user (#2321, #2336).
  CCD's Browser pane has no documented equivalent of these rules.
- **One window for any ACP agent, a real IDE one click from every file, line and hunk, and one chat live in both
  windows.** JetBrains shares the any-agent part (rows 29 and 30); the combination with rows 8 and 31 is unique.
- **A transcript log with secrets redacted,** written `rw-------`, searchable across archived chats, and readable
  without starting the agent (#2261). Air and Codex search; neither documents redaction.

### Changes at the other products since 2026-12-10, with sources

**Claude Code Desktop**
- Nothing newer than v19.9903.0 (2026-12-10): Undo clear and Redo clear in Code sessions; the Quick task button
  removed; the Edit button on waiting messages reverted in Chat
  ([desktop changelog](https://claude.com/docs/cowork/claude-desktop-changelog)).
- CLI 2.1.345 (2026-12-10) ([CLI changelog](https://code.claude.com/docs/en/changelog)). Desktop still bundles 2.1.341.
  - Plan mode decides whether to use the Explore and Plan agents.
  - `/release-notes` is renamed `/changelog`.
  - Rewind no longer overwrites your changes after a refused edit.
  - Screen reader improvements, CLI only.

**Codex app**
- 26.1209 (2026-12-10) ([changelog](https://learn.chatgpt.com/docs/changelog?type=codex-app)):
  - a failed or stalled steering message goes back to the queue;
  - the in-app browser asks before you leave a page with unsaved changes;
  - "Collapse all projects";
  - unfinished PR comment drafts come back;
  - a Code Review "Recents" toggle.
- CLI 0.177.0 (2026-12-11): switching between conversations, side chats and Command Center tasks; a steering fix
  during compaction (same changelog).
- Missed by the baseline: 26.1204 (2026-12-08) and 26.1201 (2026-12-04), fork and worktree fixes (same changelog).
  The baseline's "no desktop release since 26.1120" was wrong.
- The docs now present Codex inside the ChatGPT desktop app, through a product selector
  ([use-chatgpt](https://learn.chatgpt.com/docs/use-chatgpt.md)).

**VS Code**
- No change found. 1.151 Insiders says "last updated Dec 10", but its newest section is 2026-12-09
  ([v1_151](https://code.visualstudio.com/updates/v1_151)).

**JetBrains AI Assistant + Junie**
- No change found.
- The end-of-support conflict still stands:
  - "After January 8, 2027" ([switch-to-air](https://www.jetbrains.com/help/ai-assistant/switch-to-air.html));
  - "will remain available and supported" ([Air in IDEs FAQ](https://www.jetbrains.com/air/ides/)).

**JetBrains Air**
- No changelog newer than 2026-12-06 ([changelog index](https://www.jetbrains.com/help/air/changelog.html)).
- The docs root now lists Air in IDEs, Teams, Mobile and Governance, with no standalone app
  ([help root](https://www.jetbrains.com/help/air/), [settings](https://www.jetbrains.com/help/air/settings.html)).

**Uncertain items resolved**

| Product | Item | Answer | Source |
|---|---|---|---|
| CCD | Screen reader | Partly: "Improved screen reader support" (v18.19841.1, 2026-12-01, under General) | [changelog](https://claude.com/docs/cowork/claude-desktop-changelog) |
| Codex | Create PR button | Yes | [gitlab](https://learn.chatgpt.com/docs/third-party/gitlab.md) |
| Codex | Share | Read-only snapshot, macOS | [use-chatgpt](https://learn.chatgpt.com/docs/use-chatgpt.md) |
| Codex | Content search | Content and branch-name search of past chats | [what's new](https://learn.chatgpt.com/docs/whats-new.md) |
| Codex | Reasoning level | Reasoning slider | [long-running work](https://learn.chatgpt.com/docs/long-running-work.md) |
| VS Code | Subagents | Yes | [subagents](https://code.visualstudio.com/docs/agents/run/subagents) |
| VS Code | Accessibility | Partial: Accessible View for chat; a screen reader verbosity setting | [chat-view](https://code.visualstudio.com/docs/agents/run/chat-view), [agents-window-configuration](https://code.visualstudio.com/docs/agents/run/agents-window-configuration) |
| VS Code | Steer, queue, stop | Yes; Restore Checkpoint restores files and chat | [cheat sheet](https://code.visualstudio.com/docs/agents/reference/ai-features-cheat-sheet) |
| JB AIA | Checkpoints | File rollback only, no conversation restore, in the 2026.3 docs | [agents](https://www.jetbrains.com/help/ai-assistant/agents.html), [junie](https://www.jetbrains.com/help/ai-assistant/junie-agent.html) |
| Air | Checkpoints | None (baseline confirmed) | — |
| Air | Child sessions | Nested under the parent | [manage sessions](https://www.jetbrains.com/help/air/air-in-ides-manage-sessions.html) |
| Air | Queue | Queue without steering | [interact](https://www.jetbrains.com/help/air/air-in-ides-interact-with-the-agent.html) |
| Air | Effort | Effort slider | [interact](https://www.jetbrains.com/help/air/air-in-ides-interact-with-the-agent.html) |
| Air | Usage | AI Usage credits | [manage sessions](https://www.jetbrains.com/help/air/air-in-ides-manage-sessions.html) |

### Remaining unknowns

- **CCD:**
  - Key rebinding for first-party users. The only entry, v18.35363.2, is under the 3P heading.
  - The first-party launch date of the Projects coordinator. The only entry is 3P, v18.57950.1, with
    `projectCoordinatorEnabled` off by default.
  - A full-text transcript search UI. `/resume` searches title, folder and branch; the ✅ rests on the baseline's
    changelog source.
  - A per-session cost figure (why row 23 stays ◐).
- **Codex:**
  - The plan-approval UI in the app (only `/plan` and Shift+Tab are documented).
  - `@` file mentions in the app; only the CLI is documented.
  - The context donut. A staff forum reply says it is being restored
    ([forum](https://community.openai.com/t/why-doesnt-the-dialogue-show-the-context-size-anymore/1381853)); the docs
    do not show it.
  - A usage meter in the app.
  - Rewind that restores the conversation.
- **VS Code:**
  - The context meter, usage meter and effort picker were not re-found in the current docs. The baseline's ✅ is kept
    and not re-confirmed.
  - How cloud session rows look.
- **JB AIA:**
  - Hooks and subagents: documented only for the Junie CLI, so rows 14 and 26 stay "?".
  - Queue and steering, and accessibility: not mentioned.
  - The 2027-01-08 end-of-support conflict.
- **Air:**
  - Key rebinding: a keymap index exists, with nothing on rebinding.
  - No accessibility statement.
  - No plan-approval UI is described.
- **New rows 31 and 32:**
  - Not researched for Codex, VS Code, JB AIA or Air.
  - CCD's row 31 cell comes from the desktop docs' preview section; row 32 comes from the design #2334 copied.
- **ADE side, not user-checked:**
  - The effort chip with a real agent that offers `thought_level`.
  - Subagent cards with non-Claude ACP agents.
  - The browser pane on macOS: the readiness review says the Mac was unreachable.

## 3. The walk

**How it was run.** The app from `target/classes` with `--ade`, JDK 25, Prism `sw`, on a private Xvfb display at
1600 × 1000 with no window manager, driven by `xdotool`. A clean environment (`env -i`), a fresh `EDITORA_CONFIG_DIR`
and `HOME` in a scratch folder, `keymap cua`, AI and the AI Agent on. Two IDE projects, `shop` (three files) and
`notes`, both trusted. The agent was the test suite's `FakeAcpAgent ok` set as the Claude Code command, so replies read
`ANSWER:…`, `counted`, `offered`: judge the frames around them, not the text. Shots are cropped to the ADE window at its
default 1280 × 800. With no window manager there are no title bars, and dialogs have no frame.

### Flows walked

| Flow | Result | Shot |
|---|---|---|
| First launch, two IDE projects, no sessions | Empty state with New session and the agents found. The projects are folded under **All projects (2)**, and the Diff pane is open on nothing (V5) | 01 |
| New session from the empty state | The dialog opens on the first project of the list, not the IDE's active one (V6). `Ctrl+Enter` in First prompt starts | — |
| A turn that writes a file | Header `shop main → agent/trim-the-spaces-in-the`, the turn line, the Done card with Review and Undo, the hunk in the Diff pane. The hover row shows time, Copy, Edit and ↶ under the prompt, time and Copy under the reply, and nothing moves | 02 |
| Typing right after Start | The focus is on the sidebar's **New session** button. Typing a follow-up opened the dialog (its space) and Enter started a second, empty session in a new worktree `agent/chat` (V1) | 03 |
| Plan mode (`#planask`) | One plan card: Implement, Approve only, Reject, Open plan, More (the agent's three options). Open plan shows the Plan pane with a comment field. Implement gives "Plan approved: the agent carries it out" and the focus is in the composer | 04 |
| Context meter (`#usage`) | A bar and "90%" beside Attach files; the agent's name gives way. The bar alone does not say it is the context window | — |
| / and @ | `/` lists the agent's `/compact` and `/review` once it has offered them, and nothing before. `@` alone offers only **Git changes**; `@Ca` offers `Cart.java` and the type `Cart` | 16 |
| Queue while busy (`#hang`) | Rows with Send now, Edit, Remove. A long queued prompt squeezes its buttons to "…" (V3) | 05 |
| Stop with two prompts queued | The turn ends "(cancelled)" and both queued prompts are sent at once, one after the other (C14 ✓ live) | 06 |
| Subagents (`#subagents`) | Two subagent cards with Stop; a subagent's permission card names it ("Subagent "Check the tests": Run mvn test") and `Ctrl+Alt+Y` answers it. Done, each folds to one line; its report is under **Messages (2)**, two folds down | 07, 08 |
| Sidebar states | Needs you on top with the project's name and an amber "!", a ring while working, `…` on hover. A project heading that holds only a waiting session reads "notes 1" with no row under it | 07 |
| Side panes `Ctrl+Alt+1…9` | All nine open. The chord numbers do not follow the stripe (W20). Plan and Tasks show the same task lists with swapped words (W19). Empty states draw large empty boxes (V9) | 09 |
| Menus, palette, `Ctrl+/` | Complete, with chords. The palette names commands differently from the menus (W1). Window ▸ "Other (Editor / Tool Window)" in a window with neither | 10, 15 |
| Split view | `Ctrl+Alt+\` opens it on an empty right side, focused. `Ctrl+Alt+\` again closes it and keeps that empty side: "No session open", and the session you were in is gone from view (V2) | 11 |
| Backspace on a sidebar row | Archived at once ("Archived "New session". Undo"), then asked whether to remove its worktree (W10 ✓ live) | 12 |
| Show archived | Only archived sessions are listed; the active ones are gone (W9 ✓ live) | 13 |
| `Ctrl+F` | From a sidebar row the letters went to the filter; from the composer nothing opened and the letters went into the prompt (W6 ✓ live) | 14 |
| Narrow window, 900 × 640 | The sidebar and stripe keep their width; the centre shows the empty state; nothing overlaps | — |

### What works well

- **Permission cards for subagents** name the subagent and its command, keep the four scopes and the keys hint, and
  answer from the composer with `Ctrl+Alt+Y`.
- **The plan card** is one card with the plan in it, the agent's own options under More, and the Plan pane beside it;
  after Implement the card stays as "Plan approved" and the focus is back in the composer.
- **The hover row** reserves its space, so nothing moves under the pointer, and it fades rather than disappearing, so
  the keyboard still reaches it.
- **@ with symbols** works with no language server: `@Ca` found the type `Cart` and its line.
- **The queue** shows place numbers, a status line ("Queued: the prompt is sent when this turn ends."), and Send now,
  Edit and Remove per row.
- **Archive has Undo**, and removing the worktree is a separate question with Cancel as the default.
- **Status is never colour alone** in the sidebar: `!` for waiting, `×` for failed, a ring for working.
- **Disabled actions say why**, in the Branch menu, the menu bar and the palette.

![First launch with two IDE projects](images/ade-uiux-review-2026-12-11/01-first-launch.png)
![A turn that wrote a file](images/ade-uiux-review-2026-12-11/02-first-turn.png)
![Right after Start: the focus is on the sidebar's New session button](images/ade-uiux-review-2026-12-11/03-focus-after-start.png)
![The plan card, its More menu and the Plan pane](images/ade-uiux-review-2026-12-11/04-plan-card-and-pane.png)
![A long queued prompt squeezes its buttons](images/ade-uiux-review-2026-12-11/05-queue-long-row.png)
![Stop sent both queued prompts](images/ade-uiux-review-2026-12-11/06-stop-drains-queue.png)
![A subagent asks for permission](images/ade-uiux-review-2026-12-11/07-subagent-permission.png)
![A finished subagent, opened](images/ade-uiux-review-2026-12-11/08-subagent-expanded.png)
![The nine side panes by chord, 1 to 9](images/ade-uiux-review-2026-12-11/09-side-panes.png)
![File, Session, View and Window menus](images/ade-uiux-review-2026-12-11/10-menus.png)
![Split view closed with the empty side focused](images/ade-uiux-review-2026-12-11/11-split-closed-empty.png)
![Backspace archived the selected session](images/ade-uiux-review-2026-12-11/12-backspace-archives.png)
![Show archived hides the active sessions](images/ade-uiux-review-2026-12-11/13-show-archived.png)
![Ctrl+F from the composer typed into the prompt](images/ade-uiux-review-2026-12-11/14-ctrl-f-composer.png)
![The palette's names for the menus' commands](images/ade-uiux-review-2026-12-11/15-palette-names.png)
![/ before the agent offered commands, @ alone, @Ca](images/ade-uiux-review-2026-12-11/16-mentions.png)

### Walk findings

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| V1 | **High** | After **Start** with a first prompt, the focus is not in the composer: it stays on the sidebar's **New session** button (shot 03). Typing a follow-up does nothing until a space, which presses New session; the dialog opens on the project combo and the next Enter starts a second session, with its own worktree and branch (`agent/chat` in the walk). Starting with a first prompt is the common case. | `ui/AdeChatLifecycle.java:737-743`: `focusInput()` runs only when the prompt is blank; `send(prompt)` does not move the focus. A worktree start reaches it later, from `worktrees.create`'s callback (`:566-572`) | Focus the shown side's composer in both branches, after `send`. A test: start with a prompt, then assert the scene's focus owner is the composer's field | S |
| V2 | Medium | Closing the split view keeps the **focused** side. Opening it focuses the new, empty side, so open then close (a peek, or a mistaken `Ctrl+Alt+\`) leaves "No session open", and the session you were working in is gone from the centre. The side pane closes too (shot 11). | `ui/AdeSessions.java:2426-2430` (`close(sides.focused.center)`), `:2435` (`focusSide(sides.parked.center)` on open) | Keep the side that shows a session when the focused one is empty; with two sessions, keep the focused one as now | S |
| V3 | Low | A queued prompt longer than the row cuts its own **Send now**, **Edit** and **Remove** to "…" (shot 05). | `ui/AdeComposer.java:517-527`: the text label grows (`HGrow ALWAYS`), the buttons have no minimum width | `setMinWidth(USE_PREF_SIZE)` on the three buttons, as the composer bar does for its own (`:130-139`) | S |
| V4 | Low | Starting a session while the sidebar filter hides it: the new session is not listed ("No session matches."). Clearing the filter then showed the session selected before, not the new one waiting on you. | Seen once in the walk; the filter stays as it was (`ui/AdeSessionList.java:381-391`) | Clear the filter when a session starts or is selected from outside the list, and select the new row | S |
| V5 | Low | First launch with IDE projects and no sessions: the projects are folded under **All projects (2)**, and the empty state ("Pick a session in the list, or start a new one") does not point there. The Diff pane is open on nothing and takes 480 of 1280 px (shot 01). | `ui/AdeSessionList.java` (projects without sessions go under All projects); `config/AdeWindowState.java:24-40`, `:74` (`paneVisible` true, 480 px) | Open All projects while no project has a session, or list the IDE's recent projects in the empty state (the design's first-run screen, "Not there yet" in the guide). Start with the side pane closed until a session shows | S |
| V6 | Low | With nothing selected in the sidebar, the New session dialog opens on the first project in its list (`notes`), not the IDE's active project (`shop`). | Walk; `ui/AdeNewSessionDialog.java` (initial choice) | Fall back to the IDE's active project, then the most recently used | S |
| V7 | Low | Cancelling "Remove worktree" after Archive says "Kept the worktree of agent/chat. **Undo**". An Undo for not doing something is unclear; it undoes the archive. | Walk, status bar after shot 12 | "Archived "New session"; its worktree is kept. Undo" | S |
| V8 | Low | A subagent's head reads "Agent · Explore the code · Explore": the type shows twice when the title starts with it. Its time ("12 s") counts the wait for the user's answer. | Walk, shots 07–08; `ui/AgentSubagentCard.java` | Drop the type when the title begins with it; show the time the subagent worked | S |
| V9 | Low | Pane empty states draw a large empty bordered box under the sentence (Plan, Tasks, Run, Problems), and the Plan pane offers its comment field when there is no plan to comment on (shot 09). | Walk; `ui/AdePlanPane.java:122-136` | Hide the list and the comment field while empty, as U11's fix did for the other panes | S |
| V10 | Low | The guide is behind the menus: it names **Window → Toggle Chats List**, and its Troubleshooting explains "The menus show 'Toggle Chats List'", but the menu now says **Toggle Sessions List**. The paragraph on **Filter sessions** and **Show archived** sits under Notifications. | `user-docs/guide/ade.md:121`, `:262-264`, `:1156-1159` | Update the guide; move the paragraph to The sidebar | S |
| V11 | Low | Auto-named branches cut the prompt at a word count, so they end mid-phrase (`agent/trim-the-spaces-in-the`) and keep the prompt's own markers (`agent/plan-the-cart-work-planask`). | Walk; `ui/AgentWorktrees.java:33-52` | Drop stop words at the end; cut at a length rather than a word count. See also W11 | S |

## 4. Findings from the code

### Chat surfaces: transcript, composer, cards, side sessions, first run

**Transcript**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| C1 | Medium | A long pasted prompt (a log, a stack trace, a spec) shows whole, up to 200,000 characters, with no fold. The reply ends up far below, and the card is one 200k-character `Label`, which the T14 fix avoided for replies only. | `ui/AdeTranscriptEntry.java:138` (cap 200,000, `ui/AgentPanel.java:86`), `:164` `new Label(text)`; replies get 4,000 at `:350`, `:364` | Fold a prompt past ~15 lines or ~2,000 characters with "Show the whole prompt (N lines)", as `AdePlanCard` folds plans (`ui/AdePlanCard.java:146-168`); build the folded text only | S |
| C2 | Medium | Scrolled up while the agent works, nothing says more has arrived: replies, a permission card, a plan card and the wrap-up land off screen. The only way down is `Ctrl+End`, which nothing shows. | `ui/AdeTranscript.java:1343-1345` (follows only at the end), `:931`, `:1380-1384` | A "↓ Latest" pill at the bottom right while not following and entries arrived; amber "↓ Waiting on you" when a card waits; click or Enter scrolls and follows | S |
| C3 | Medium | A finished subagent shows its report as one line cut with "…". Opened, it lists its tool calls and **Messages (n)**, where the report is, two folds down (walk, shot 08). The card's Copy copies its title. | `ui/AgentSubagentCard.java:109`, `:172`; `ui/AdeTranscriptEntry.java:548-549`; `ui/AdeTranscript.java:832-849` | When done, the opened card ends with a **Report** row rendered as Markdown, folded past N lines; Copy copies the report | S |
| C4 | Medium | A changed file's link (the turn line, the wrap-up card, a tool card) opens an **IDE window**, not the ADE's Diff pane. Reviewing a turn file by file means leaving the ADE each time. | `ui/AdeSessions.java:1273-1276` (`onOpenLocation` → `windows.openInIde`); used by `ui/AdeTranscriptEntry.java:1034`, `ui/AdeTurnCards.java:1040-1046`, `ui/AgentTurnSummary.java:173-177` | A file link shows the Diff pane on that file; Open in IDE stays in its menu and on Shift+click | S |
| C5 | Low | A turn that touched many files puts every file link inline (200 files, 200 links), and the last turn's files show twice: the turn line, then the wrap-up card right under it (walk, shot 02). | `ui/AdeTranscriptEntry.java:1013-1037`, `ui/AgentTurnSummary.java:160-168` (no cap); `ui/AdeTranscript.java:916-925` | Cap at ~8 with "+N more" (`ListCap`, as plans do); hide the turn line's links while its wrap-up shows | S |
| C6 | Low | A prompt's hover row has two "edit" buttons: a pencil "Edit in the prompt box" (appends, rewinds nothing) and ↶ "Rewind to here and edit this prompt". Which one undoes the turn is unclear, and "prompt box" is the IDE's word. | `ui/AdeTranscriptEntry.java:176-183`, `:215`; `messages:7623`, `14720`, `15336` | Pencil: "Copy to the composer"; ↶: "Rewind and edit…" | S |
| C7 | Low | ↶ shows where it cannot work: during a turn, and on prompts replayed from the log. Pressing it gives only a status-line refusal. | `ui/AdeTranscriptEntry.java:180-183`; `ui/AdeRewind.java:171-179`; `ui/AdeChatLogs.java:220-262` | Show ↶ only for turns the rewind book knows; disable it while busy, with the reason as its tooltip | S |
| C9 | Low | The busy row says "Working…" with a spinner while the turn waits on your permission or plan answer (walk, shots 03, 04, 07). No elapsed time. ✓ live | `ui/AdeTranscript.java:235-241`, `:892-895` | "Waiting on you" while a card waits; "Working · 1 m 12 s" otherwise | S |
| C10 | Low | The transcript's empty state is the IDE panel's text ("Every change it makes shows here before you keep it"; in the ADE it shows in the Diff pane), and it drops the panel's hint about `@` and `/`. | `ui/AdeTranscript.java:208-212`; `messages:7504`, `7507` | An ADE lead naming the Diff pane, plus the `@` and `/` hint | S |
| C11 | Low | Past 20,000 entries or 1M characters the oldest turns leave the view with no marker; `Ctrl+Home` lands mid-session as if it were the start. | `ui/AdeTranscript.java:950-971`; `session/TranscriptModel.java:63-66` | A first line: "Earlier turns are not shown here. Search Sessions finds them in the log." | S |
| C12 | Low | **Still open (re-check observation 6).** In a closed session's preview, a plan approval reads "Asked for permission: Ready to code?", and a turn's files are names with no links. | `ui/AdeChatLogs.java:241-256` | Log the plan wait and answer as their own notes and show them as the answered plan card | S |
| C13 | Low | An opened subagent's **Messages (n)** show its Markdown as raw text. Its Stop button has no name of its own, so several running subagents all read as "Stop" to a screen reader. | `ui/AdeTranscriptEntry.java:663-705`; `ui/AgentSubagentCard.java:49`, `:79-86` | Render with the reply renderer; accessible text "Stop subagent {name}" | S |

**Composer**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| C14 | Medium | **Stop or Esc does not stop when prompts are queued.** The turn ends and the next queued prompt goes at once (walk: both went, shot 06). A failed turn drains the queue the same way. Stop's tooltip says only "Stop the turn (Esc)". ✓ live | `ui/AdeChatActions.java:540-566`, `:576-601`; `ui/AdeComposer.java:433-435`; `messages:14646` | Decision 1: Stop pauses the queue ("Queue paused"), Send now goes on | S |
| C15 | Medium | The ADE's `/` list has only the agent's own commands. The IDE panel also offers Editora's `/model`, `/mode`, `/review`, `/undo`, `/copy`, `/new` and more. Before the agent has offered its commands (a closed session, an agent starting, another agent) `/` shows nothing and says nothing (walk, shot 16). | `ui/AdeChatActions.java:425-434` vs `ui/AgentCoordinator.java:2298-2324`; `ui/AgentPromptAssist.java:331-338` | Offer Editora's rows that make sense here before the agent's; "The agent's commands show once it has started" while it has none | S–M |
| C16 | Medium | The plan-usage warning shows over every session's composer, whatever its agent: a Codex or Gemini session reads "⚠ Plan limit reached: Current session · resets in 1 h". "Session" there is Claude's 5-hour window, while the same composer's meter tooltip says "This session: $0.01". | `ui/AdeSessions.java:314-317` (no agent check); `ui/AdePlanUsage.java:263-266`, `:381-391`; `messages:15342`, `15346`, `15362-15363`; `docs/ade-plan-usage.md` says Claude Code only | Warn only on Claude Code sessions, and say whose limit: "⚠ Claude plan: 5-hour limit reached · resets in 1 h 5 min" | S |
| C17 | Low | The composer stays three rows tall; a long prompt scrolls inside three lines. | `ui/AdeComposer.java:116-117`, `:192` | Grow with the text up to ~40 % of the column | S |
| C18 | Low | The first `@` in a folder not yet read shows only **Git changes** until the walk lands, with no "Finding files…" row (walk, shot 16). In a session with no folder `@` shows nothing. | `ui/AdeMentions.java:70-90` | A "Finding files in {folder}…" row; "This session has no folder: attach files with 📎" | S |
| C19 | Low | Chords are not shown where you look: the mode, model and effort chips' tooltips have none, Send's "(Enter)" is written into the string, and Implement, Reject, rewind and retry have no default chord. Shift+Tab, which the palette text names as Claude Code's mode cycle, is plain focus traversal here. | `ui/AdeChoiceChip.java:79-88`; `messages:15311`, `15299`; `keymaps/cua.json:82-115` | `CommandTips.name` on the chips and Send; default chords for Implement and Reject at least | S |
| C20 | Low | **Still open (2026-12-10 note).** The mode, model and effort menus open downward from a composer at the window's bottom edge. | No `setPopupSide` in `ui/Ade*.java`; `ui/AdeChoiceChip.java:33-44` | `setPopupSide(Side.TOP)` | S |
| C21 | Low | "📎 Attach files" opens a file chooser but has no ellipsis, and on a narrow bar it shrinks to the emoji alone. | `messages:7517`; `ui/AdeComposer.java:274-283` | "Attach files…"; an icon from `Icons` | S |

**Turn cards, plan, tasks, recap**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| C22 | Medium | **A recap button the agent offers sends a prompt you cannot see.** The button shows its label ("Yes, go on"); the text it sends, up to 2,000 characters written by the agent, is only in its accessible help, and pressing sends at once. | `ui/AdeRecapAsker.java:103-105`; `ui/AdeTurnCards.java:1128-1141`; `ui/AdeChatActions.java:246-249` | Decision 7: a tooltip with what it sends; when the text differs from the label, put it in the composer for Enter | S |
| C24 | Low | The Plan pane's comment sends with **Ctrl+Enter**, the composer with Enter, and neither the field nor its button says so. | `ui/AdePlanPane.java:122-136`; `messages:14736` | Say "(Ctrl+Enter sends)", or send with Enter | S |
| C25 | Low | Stale or vague palette texts: "Implement the Plan … as the task list's Implement does" (it is the plan card now), "Session: Rewind to Here…" (from the palette, "here" means nothing), "Session: Press the Recap's First Button". | `messages:15033`, `15141-15158` | "…as the plan card's Implement does"; "Session: Rewind…"; "Session: Run Recap Action 1" | S |
| C26 | Low | A long plan's "Show the whole plan (N lines)" cannot be folded again, and the cut at line 20 can split a list or a code fence. | `ui/AdePlanCard.java:146-168`, `:215-224` | A "Fold the plan" link; cut at a block boundary | S |

**Side sessions, hand-off, first run, i18n**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| C28 | Low | The hand-off has two names: the ADE's "Hand Off to Worktree…" and the IDE's "Move Chat to Worktree", and the ADE string sends the user to the other name. Its title is "Hand off", its button "Hand Off". | `messages:14930`, `15008-15009`, `15019` | One name in both windows, one casing | S |
| C29 | Low | A side session's note card says "· 3 minutes ago" for good (fixed when built). A "needs you" note stays amber after you answered. A side session is "waiting on you", a subagent "waiting for you". | `ui/AdeSideNoteCard.java:105-108`, `:114-116`; `messages:14585` vs `7485` | A clock time or a ticking label; mark an answered note answered; one phrase | S |
| C30 | Low | First launch with AI off: **Turn on AI** and **New session** are both accent buttons, so the first step is unclear. With no agent found, New session is still the main button and "Install one, such as Claude Code" gives no link or command. The column does not scroll. | `ui/AdeFirstRun.java:117-118`; `ui/AdeEmptyStates.java:73-88`; `messages:14687` | Accent only the first needed step; an install command or a guide link; a scroll pane around the column | S |
| C31 | Low | Lines glued together in code fix English word order for every language: "Session 34%", "Thu 10:00", the side note's status line, a queue button's accessible name. | `ui/AdePlanUsage.java:300-302`, `:349-353`; `ui/AdeSideNoteCard.java:107-109`; `ui/AdeComposer.java:537` | Message patterns with arguments | S |

### Window, sidebar, header, New session dialog, side panes

**Window and chrome**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| W1 | Medium | The same command has two names: the menus say **Next Session**, **Go to the Prompt**, **Stop the Turn**, **Choose Mode…**; the palette says "Agent: Next Chat", "Agent: Go to the Chat", "Agent: Stop", "Agent: Select Mode" (walk, shots 10, 15). Window ▸ "Other (Editor / Tool Window)" in a window with neither. The palette's prefixes mix Agent, Session, ADE, Window, Side Pane, Diff, Plan, Run, Preview, and Toggle Split View sits under Session. ✓ live | Only the menus use the ADE's own titles: `ui/AdeChrome.java:144-155`, `messages:15278-15302`; the palette uses the commands' titles: `ade/AdeController.java:354`, `messages:7436-7454` | Have the palette take the same own-title override as the menu bar; "Next Region" / "Previous Region" for the region cycle | S |
| W2 | Medium | "Chat" and "session" name the same thing. The sidebar, header, menus and dialogs say session (about 245 strings); the panes say chat ("Changed by the agent in this chat", "Open a chat to preview its app"), and so do the side-session strings and the guide (217 "chat", 120 "session"). In one dialog: "Archive All" / "Only This Chat" under "Archive Session". | `messages:14365`, `14368-14369`, `14376-14377`, `14430-14437`, `14510`, `14534`, `14546-14551`, `14809`, `15401`; `user-docs/guide/ade.md:3`, `:141` | Decision 2; sweep the ~35 "chat" strings and the guide; a catalog guard for mixed strings | M |
| W3 | Medium | Eight palette entries go to the IDE with names that hardly differ: Show IDE Window, Show IDE Window on the Project, Side Pane: Show in IDE, Side Pane: Open in IDE, Diff: Open in IDE, Session: Open Folder in IDE, Session: Open Project in IDE, the header's Open Worktree. The folder panes' **Open in IDE** does four different things. | `messages:14290-14293`, `14348-14351`, `14846`, `14872-14873`, `14922`, `14952-14953`; `ui/AdeFolderPane.java:59-64` | A distinct verb each ("Terminal in IDE", "Open Selected in IDE"); fold "Open Folder in IDE" into Show IDE Window | S |
| W4 | Medium | The ADE's own settings (notifications for waiting, done and failed; auto-advance) can be changed only from an IDE window: `ade.changeSetting` is registered there alone, and the ADE has no Settings row. Auto-advance says "Moved on to …" and not how to turn it off. **Still open (U15 part):** keep-awake has no setting. | `ui/SettingCommands.java:663-683`, `:789`; `ui/AdeSwitches.java:16-23`, `:64-72`; `ade/AdeController.java:586-613`; `messages:14896` | Decision 6: `ade.changeSetting` in the ADE palette, View ▸ Settings… on the ADE page, a keep-awake switch there | S |
| W5 | Medium | A desktop notification cannot be clicked to reach its session. Outside the sidebar nothing counts the sessions waiting: the design's waiting count in the header was not built, so with the sidebar hidden a waiting session shows only in the status bar. | `ui/AdeAttention.java:163-191` → `terminal/DesktopNotifier.java:161` (title and body only); `ade/AdeController.java:549-573`; `docs/ade-ui-design.md:32-35` | A "⚠ 2 waiting" pill in the header that runs Go to Next Waiting, the count in the window title, and a default action on notifications (`notify-send -A`, the toast's `launch` on Windows) | M |
| W6 | Medium | **Still open (U16 part).** Find in Transcript and Search Sessions exist but have no chord, and the keymap's `Ctrl+F` and `Ctrl+Shift+F` are not registered in the ADE. From the composer, where the focus nearly always is, `Ctrl+F` does nothing (walk, shot 14). Merges C8. ✓ live | `keymaps/cua.json:19`, `:25`; no `find.show` or `search.inFiles` in `ade/` or `ui/Ade*.java`; the transcript's own handler `ui/AdeTranscript.java:221-226`; `docs/ade-ui-design.md:149-150` | Register Find in Transcript under `find.show` and Search Sessions under `search.inFiles` (as `edit.toggleComment` is aliased, `ade/AdeController.java:330-331`) | S |
| W7 | Low | No Help menu: no User Guide, Report a Problem or About in a window labelled Alpha. | `ade/AdeController.java:586-613`; `messages:123-126` | A Help menu with the guide's ADE page, Report a Problem… and Keyboard Shortcuts | S |
| W8 | Low | In split view each strip says "● Left side (focused)" / "○ Right side", not which session it shows, and the unfocused side's title shows nowhere. | `ui/AdeSplitView.java:183-191`; `messages:14621-14624` | The title in the strip; "Left / Right side" in the accessible text | S |

**Sidebar**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| W9 | Medium | **Show archived** is a check box, which reads as "add the archived ones", but it switches to a list of archived sessions only: every active session disappears, those waiting on you and Needs you included (walk, shot 13). ✓ live | `ui/AdeSessionList.java:279`, `:448-451`, `:1209-1210`, `:1237-1238`; `messages:14477-14478`, `14484` | Decision 5: an Active / Archived switch at the top that keeps Needs you | S |
| W10 | Medium | **Backspace archives the selected session.** Typed letters go to the filter, but Backspace does not follow them: type "par", ↓ to the first match, Backspace to fix the filter, and the session is archived (walk, shot 12). Undo is only in the status bar. ✓ live | `ui/AdeSessionList.java:1605-1611` (Delete or Backspace archives) vs `:1666-1680` | Backspace edits the filter while it has text; archive on Delete only | S |
| W11 | Medium | A first prompt in Russian, Chinese, Hindi (three of the eleven UI languages) or any non-Latin script names every worktree branch `agent/chat`, `agent/chat-2`, …, so the sidebar, header and PR pane cannot tell them apart. | `ui/AgentWorktrees.java:33-52` (NFD, `[^a-z0-9]+`, `"chat"` when empty) | Date and short id (`agent/2026-12-11-a3f`) or transliteration when nothing ASCII is left; show the name in the dialog before Start | S |
| W12 | Low | A row's second line is "Pinned · ⎇ branch · 3 minutes ago · Claude Code": a long branch pushes the age (what users scan for) past the "…", and every row repeats the agent's name. | `ui/AdeSessionList.java:1567-1578`, `:1821-1825` | Age first, then the branch cut in the middle, the agent only when not the default; the full branch in the tooltip | S |
| W13 | Low | `Ctrl+1…9` count rows as the list shows them now; projects sort by activity, so the session behind `Ctrl+3` changes whenever a turn ends elsewhere (seen in the walk), and no row shows its number. | `ui/AdeAttention.java:148-156`; `ui/AdeSessionList.java:1335-1337` | Show the digit on the first nine rows while Ctrl is held | S |
| W14 | Low | "Session" means three things: the sidebar's **Sessions**, the plan-usage footer's "Current session" (Claude's 5-hour window) and an untitled session's title **New session**, the same words as the button above it (walk, shot 12). Merges C23's usage part. | `messages:15346`, `15350`, `14577`, `14580` | "5-hour limit" in the footer; "Untitled session" | S |
| W15 | Low | Strings built in code that translators cannot reorder: "Needs you (3)", "parent › title", "⑂ 2", accessible texts joined with ", ", the Run pane's "✔ Passed: …", Open PR's "summary: first". | `ui/AdeSessionList.java:1921`, `:1971`, `:1988`, `:1994-2034`; `ui/AdeSessionHeader.java:265`, `:447`; `ui/AdeRunTestPane.java:318-320`; `ui/AdeOpenPr.java:172` | Catalog patterns, or a per-locale list join | S |

**Header, ways back, PR, New session dialog**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| W16 | Medium | Merge, squash and Push commit the worktree's files with the session's title as the message, the first prompt as typed ("fix the thing pls"), and the question does not let you change it. Open PR has an editable title and description. | `ui/AdeWaysBack.java:428`, `:561`; `ui/AdeWaysBackFlow.java:240`; `messages:14975`, `14983`; `ui/AdeOpenPr.java:193-197` | A message field in the question, prefilled as now | S |
| W17 | Low | Two "branch" controls side by side: the branch name is a link that opens an IDE window, and **Branch ▾** holds Review, Merge, Cherry-pick, Push, Hand off and Open in IDE. Open PR is not in that menu. | `ui/AdeSessionHeader.java:102-103`, `:143`, `:306-326`; `messages:14939-14942` | The link copies the branch name or opens the menu; Open PR… (and Fix Checks) in the Branch menu | S |
| W18 | Low | In First prompt, Enter starts the session; the hint says only "Optional: sent as the session starts", so a multi-line prompt starts after its first line. The base branch is free text with no list, and left empty it means "the branch checked out" without naming it. | `ui/AdeNewSessionDialog.java:429-444`; `messages:14658`, `15276`; `ui/AdeWorktreeChoice.java:31-32`, `:71` | "Optional. Enter starts, Shift+Enter for a new line"; an editable combo of local branches with "main (checked out)" | S |

**Side panes**

| id | sev | What the user sees | Evidence | Suggested fix | size |
|---|---|---|---|---|---|
| W19 | Medium | **Plan** and **Tasks** overlap, with swapped words: Plan shows the current task list and the plan to approve, and its empty state says "No task list in this turn"; Tasks shows the history of the same lists and says "Every plan the agent sends…" (walk, shot 09). "Plan" also names Claude's subscription in "Plan usage". Merges C23. ✓ live | `ui/AdePanes.java:543-544`; `messages:14342-14345`, `14444-14456`, `14690-14712`; `docs/ade-side-panes.md:138-140`, `:171-173` | Decision 3: one Plan pane; "task list" for task lists, "plan" only for plan mode, "Claude usage" for limits | M |
| W20 | Low | The stripe reads Diff, Plan, Tasks, Terminal, Files, Run, **Preview**, Problems, PR, but Preview is `Ctrl+Alt+9`, Problems 7, PR 8; the Side Panes submenu reads 1 2 3 4 5 6 9 7 8 (walk, shot 09). ✓ live | `config/AdeWindowState.java:44-45`; `keymaps/cua.json:88-96` (all nine keymaps); `ade/AdeController.java:620-626` | Decision 4: move Preview to the end of the stripe | S |
| W21 | Low | The pane column has no hide (×) button, unlike the IDE's tool windows. A pane's chord on a shown but unfocused pane hides it, so reaching the open Diff pane from the composer takes the chord twice. | `ui/AdePanes.java:119-121`; `ui/ToolWindowPanel.java:65`; `ade/AdeController.java:1116-1127` | The IDE's hide button; the chord focuses a shown pane and hides it only when focused | S |
| W22 | Medium | In the Diff pane's agent-changes scopes a file row shows only the file **name**, with no folder and no tooltip, so two `index.ts` look the same; the Branch scope shows the path. At 480 px a deep path loses its name first. | `ui/AdeDiffPane.java:786-789` vs `:867`; `:1407-1438` | The relative path in every scope, cut at the front, the full path in a tooltip | S |
| W23 | Low | Hunks are kept or undone one at a time: no file-level Keep or Undo, no Keep all. The single-letter keys (K, U, R, S, Enter) are shown nowhere. | `ui/AdeDiffPane.java:1005-1024`, `:1046-1052`, `:1427-1459`; `messages:14827`, `14836` | K, U and R on a file row act on the file; tooltips with the key; Keep all in the pane's menu | S |
| W24 | Medium | **Still open (U14, Run part), widened.** The panes show what is wrong but none hands it to the agent: Run has no Run tests and no "Ask the agent to fix", Problems no "Fix with agent", the PR pane's checks can only be copied (Fix checks is only on the banner). The design draws all of them. | `messages:14389-14410`; `ui/AdeRunTestPane.java:108-123`; `ui/AdePrPane.java:121-125`; `ui/AdeProblemsPane.java:66-75`; `docs/ade-ui-design.md:19-21` | One shared **Ask the Agent** that drafts a prompt from the row (failure with its stack, diagnostic with file:line, check with its log) without sending; Run Tests in the Run pane | M |
| W25 | Medium | The Problems pane lists only what a language server reported. With no server for the folder it says "No problems in the files this chat changed (3).", which reads as a clean bill when nothing checked them. The walk showed this with LSP off (shot 09). ✓ live | `ui/AdeProblemsPane.java:120-125`, `:165-175`; `messages:14436` | Name the servers that checked ("Checked by pyright"), or "No language server checks these files here" | S |
| W26 | Low | Files pane: no filter and no "changed only" toggle; a folder past 2,000 entries shows "(N more not shown)" with no way to the rest; the design's Git letters show only as ✎. | `ui/AdeFilesPane.java:53`, `:263-264`, `:591`; `messages:14376`, `14384` | A "Changed only" toggle and a filter field | S |
| W27 | Low | PR pane: a check row can only be copied (Enter does nothing, no log link); no "Open in browser" for the PR; **Open PR…** greyed with only the pane's line to say why; Open PR always opens a ready PR. | `ui/AdePrPane.java:76`, `:121-125`, `:243`; `ui/AdeOpenPr.java:146` | Enter opens a check's log; Open in Browser; hide Open in IDE with no PR; a Draft box | S |
| W28 | Low | Preview pane: no "Open in your browser" while a page shows (only in the no-browser state), and the Run pane's **Open** on an app opens the system browser, not the Preview pane. | `ui/AdePreviewPane.java:294`, `:1202`; `messages:14356-14357` | Open in Your Browser in the preview row; Run's Open shows the Preview pane | S |
| W29 | Low | Docs behind the code: `ade-side-panes.md` says the panes have no chords and the palette is missing (both built); `ade-ui-design.md` lists the waiting count and two chords no keymap has. | `docs/ade-side-panes.md:102-108`; `docs/ade-ui-design.md:32-35`, `:103`, `:108` | Update both | S |

### Missing against Claude Code Desktop and Codex (not counted above)

- A jump-to-latest pill and a new-activity marker (C2).
- Copy or export of a whole session (Claude Code's `/export`). Search Sessions reads the logs, but nothing writes them
  out.
- Elapsed time or tokens on the working row (C9).
- Fork or "branch from here": Edit appends to the draft and ↶ rewinds in place.

### Not checked

- macOS and Windows (the Mac was unreachable; the Windows smoke of 2026-12-11 is the latest there).
- A real Claude Code CLI turn, so the plan-usage footer and the Preview pane with a running app were not seen live.
- Dark theme, high zoom and a screen reader (the code reads above cover accessible text).
- Desktop notifications (no notification daemon on Xvfb) and Auto-fix AF2 (an open PR, #2337).

## 5. Fix plan

Sizes are focused days. Batches touch separate files where possible, so they can run in parallel; the naming pass
(F5) touches the 11 catalogs and should run alone or last.

| Batch | Findings | Files | Size |
|---|---|---|---|
| F1 Focus and traps | V1, V2, W10, W9 (after decision 5), V4 | `AdeChatLifecycle`, `AdeSessions` (split), `AdeSessionList` | 1.5 d |
| F2 Find and chords | W6, W20 (after decision 4), W21, C19, C20, W13 | `ade/AdeController`, keymaps, `AdeChoiceChip`, `AdePanes` | 1.5 d |
| F3 Queue and composer | C14 (after decision 1), V3, C15, C17, C18, C21, C16 | `AdeChatActions`, `AdeComposer`, `AdeMentions`, `AdeSessions` (usage line) | 2 d |
| F4 Transcript and cards | C1, C2, C3, C4, C5, C7, C9, C11, C12, C13, C22 (after decision 7), C26, V8 | `AdeTranscript*`, `AgentSubagentCard`, `AdeTurnCards`, `AdePlanCard`, `AdeChatLogs` | 3.5 d |
| F5 Naming pass | W1, W2 (after decision 2), W3, W14, W19 wording, C6, C10, C24, C25, C28, C29, V7, C31, W15 | `AdeChrome`, `CommandPalette`, 11 catalogs, the guide | 2.5 d |
| F6 Panes hand off to the agent | W24, W25, W22, W23, W26, W27, W28, V9, W19 merge (after decision 3) | `AdeRunTestPane`, `AdeProblemsPane`, `AdePrPane`, `AdeDiffPane`, `AdeFilesPane`, `AdePreviewPane`, `AdePlanPane`, `AdeTasksPane` | 4 d |
| F7 Attention, settings, help | W5, W4 (after decision 6), W7, W8, V5, V6, C30 | `AdeAttention`, `DesktopNotifier`, `ade/AdeController`, `SettingCommands`, `AdeFirstRun`, `AdeNewSessionDialog` | 2.5 d |
| F8 Ways back and branches | W16, W17, W18, W11, V11, W12 | `AdeWaysBack*`, `AdeSessionHeader`, `AdeWorktreeChoice`, `AgentWorktrees`, `AdeSessionList` (row line) | 2 d |
| F9 Docs | V10, W29, the guide pages the batches change | `user-docs/guide/ade.md`, `docs/ade-side-panes.md`, `docs/ade-ui-design.md` | 0.5 d |

About 20 focused days in all. F1 is the one to do first: V1 creates worktrees the user did not ask for.
