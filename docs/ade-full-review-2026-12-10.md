# ADE full review, 2026-12-10

Reviewed `origin/feat/ade` at **`98617fa82`** (Merge PR #2252, mode and model pickers). This is a review: it fixes
nothing. It has three parts: features against Claude Code Desktop, the Codex app, VS Code Copilot, JetBrains AI
Assistant with Junie, and JetBrains Air; UX/UI from walking the real app; and a code review. It ends with a fix plan.
Earlier reviews' closed items are not repeated: [ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md),
[ade-review-2026-12.md](ade-review-2026-12.md), [ade-review-2026-12-round2.md](ade-review-2026-12-round2.md),
[ade-pauta-audit-2026-12.md](ade-pauta-audit-2026-12.md), [ade-smoke-2026-12.md](ade-smoke-2026-12.md) and the M6
checks. [ade-projects.md](ade-projects.md) is built in PR #2255 (open, branch `feat/ade-projects`), so the sidebar's
grouping is not treated as a gap here; section 6 is a short code review of that PR.

## 1. Summary

The ADE is a sound alpha. Its core loop works: start a session in a worktree, watch the turn, answer permissions from
the keyboard, review hunk by hunk with Keep and Undo, rewind, take the work back by merge, cherry-pick, push or PR. On
review depth and IDE links it is ahead of every product compared. It is behind on the composer (no @-mentions,
attachments, slash commands, history or queue), on showing context and cost, and on search. The code is careful
about threading and data safety: no path was found that loses commits or uncommitted files. The worst bug is a replay
that makes the window jump away from the chat you just opened.

| Part | High | Medium | Low |
|---|---|---|---|
| UX/UI (U) | 1 | 7 | 9 |
| Code, new (L, W, T) | 1 | 9 | 30 |
| Code, still open from earlier reviews | — | — | 8 |
| PR #2255, projects sidebar (section 6) | — | 2 | 5 |

### Top 10 actions

1. **Stop the chat jump (T1, T2, batch B1).** Showing a chat replays its answered permissions into auto-advance, so
   the ADE jumps to another waiting chat. The same replay runs git for the chat being left. One guard, half a day.
2. **Make the first run work (U1, B6).** With AI off (the default) New session makes a chat that cannot run and says so
   only in the status bar, pointing at Settings the ADE does not have. Add a Turn on AI card and refuse Start until then.
3. **Make the ways back safe (W1, W2, B2).** Push commits a running turn's half-written files; Merge lands what is
   there after the question, not what was confirmed; a reused branch name adopts an old merged PR and archives the new
   chat.
4. **Fix the Claude Code CLI resume (L2, B3).** After an idle release its transcript shows twice and Rewind numbers
   break. Add a fake-agent scenario so the tests can see it.
5. **One plan card (U2, L3, T5, B5).** Today a plan gets two controls for one decision, its text is only in a side
   pane, it vanishes after Implement, and an idle release drops its buttons.
6. **Composer parity (U4, B7, B8).** @-mentions, attachments, the agent's slash commands, prompt history, then a
   queue. The IDE panel already has most of it.
7. **Context meter and usage (U5, B9).** The events arrive and are dropped.
8. **Lifecycle robustness (L1, L4, round 2 K4, B4).** A chat deleted from an IDE window keeps its agent running in the
   ADE; closing the ADE during a worktree make starts the chat anyway; the close paths have no try/finally.
9. **Transcript streaming and memory (T3, T4, B10).** Tail-only rendering, as the IDE panel already does, and tool
   output counted in the memory bound.
10. **Write the transcript log, then find and search (U17, U16, B16).** A closed chat cannot be read without starting
    its agent, because `sessions/<id>.jsonl` is never written; with it come a read-only view, find, search across
    chats and export.

### Decisions for adl

1. **Turning AI on from the ADE (U1).** May the ADE's first-run card switch AI and the AI Agent on itself (with the
   same "what is sent where" line as the IDE), or must it send the user to the IDE's Settings?
2. **Plan approval (U2).** One card with Implement / Approve only / Reject / Open plan and the agent's own options
   under "More", instead of two controls?
3. **Prompt queue or steer (U4).** While a turn runs, should Send queue the prompt for after the turn (Air, Codex
   default) or send it into the running turn (Claude Code's steer)? Recommendation: queue, with Send now on the row.
4. **Trust (U6).** Ask once about the project and its agent worktrees, trusting the project folder, instead of each
   worktree folder?
5. **Busy chats (L6, L7, W1).** Should Archive ask when the chat is working, should Quit count ADE turns when an IDE
   window is open, and should Push refuse while a turn runs or push only the commits?
6. **Terminal chords (U8).** Which ADE chords pass through the Terminal pane by default (proposed: `tool.ade*`,
   `ade.*`, the three permission answers, Toggle Split View)?
7. **Order of work (L11).** Split `AdeSessions` (B17) before or after the lifecycle fixes (B4)? Before costs two days
   but puts L1, L4 and L10 behind one disposed guard.

## 2. Feature matrix

Editora ADE was checked in the code and in the running app at `98617fa82`. The other products were checked in their
public docs and release notes on 2026-12-10; none was installed or driven. This updates the product table in
[ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md) (2026-12-08) and adds JetBrains AI Assistant and Junie.

**Key:** ✅ has it · ◐ partial · ✗ missing · n/a not applicable (an ADE non-goal) · ? unknown from public docs.
**Products:** CCD = Claude Code Desktop (Code tab); Codex = the Codex app (Codex view in the ChatGPT desktop app);
VS Code = Copilot Chat, agent mode, Agents window and agent sessions (1.150, 2026-12-09); JB AIA = JetBrains AI
Assistant + Junie in the IDE; Air = JetBrains Air (Air in IDEs, Air Teams, Air mobile).

| # | Feature | Editora ADE | CCD | Codex | VS Code | JB AIA | Air | ADE notes |
|---|---|---|---|---|---|---|---|---|
| 1 | Parallel sessions | ✅ | ✅ | ✅ | ✅ | ◐ | ✅ | Sidebar grouped by folder or status (by the IDE's projects, with Needs you on top, in #2255), split view of two, cap of 6 live external agents |
| 2 | Worktree per session | ✅ | ✅ | ✅ | ✅ | ✗ | ✅ | On by default for Git; cap 15 with snapshots; Hand off both ways; trust asked per worktree (U6) |
| 3 | Projects and grouping | ◐ | ✅ | ✅ | ✅ | ◐ | ✅ | Folders at `98617fa82`; #2255 makes the sidebar a tree of the IDE's projects, adds a Project combo to New session and "N in ADE" in the IDE (✅ once merged) |
| 4 | Permission modes | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | The agent's own modes: chip, picker (`Ctrl+Alt+.`), Next mode; an unknown id shows raw (U13) |
| 5 | Model and effort | ◐ | ✅ | ✅ | ✅ | ✅ | ✅ | Model chip and picker; no effort or reasoning level |
| 6 | Plan mode and approval | ◐ | ✅ | ◐ | ✅ | ✅ | ◐ | Implement / Approve only / Reject / Open plan and plan comments; two controls, plan not in the transcript (U2) |
| 7 | Approval scopes and rules | ✅ | ✅ | ✅ | ✅ | ✅ | ◐ | Once / session / always in project, command prefixes, keys; no "reject with a reason" (U9) |
| 8 | Diff review | ✅ | ◐ | ✅ | ✅ | ◐ | ◐ | Four scopes, Keep/Undo per hunk, Mark as reviewed, send review comments; comments are added in the IDE |
| 9 | PR and CI | ◐ | ✅ | ✅ | ✅ | ◐ | ◐ | Open PR, checks banner, Fix checks as a draft, archive on merge; merge, auto-merge and Auto-fix are not here |
| 10 | Checkpoints, rewind, undo | ◐ | ✅ | ◐ | ✅ | ✅ | ✗ | Rewind to here (files only), turn Undo, hunk Undo; the agent's context is not rewound |
| 11 | Attachments and @-mentions | ✗ | ◐ | ◐ | ✅ | ✅ | ✅ | The IDE panel has both; the ADE composer has neither (U4) |
| 12 | Slash commands | ✗ | ✅ | ✅ | ✅ | ✅ | ◐ | The agent's `available_commands` reach `AgentSession` but the ADE composer offers none (U4) |
| 13 | MCP servers and tools | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Editora's MCP tools with no IDE window (windowless bridge); servers managed in IDE Settings |
| 14 | Hooks | n/a | ✅ | ✅ | ✅ | ? | ◐ | The agent's own hooks run (Claude Code CLI); Editora adds none |
| 15 | Skills and instructions | ◐ | ✅ | ✅ | ✅ | ✅ | ✅ | `AGENTS.md`/`CLAUDE.md` are the agent's; no UI; `editora:ask` recap offers need an instruction |
| 16 | Background and cloud tasks | n/a | ✅ | ✅ | ✅ | ◐ | ✅ | Chats run while not shown; cloud is a non-goal |
| 17 | Remote control, mobile | n/a | ✅ | ✅ | ✅ exp. | ✗ | ✅ | Non-goal |
| 18 | Notifications | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Needs you / done / failed, each off / not viewing / always; badges; keep-awake (no setting to turn off) |
| 19 | Search across sessions, find | ◐ | ✅ | ✅ | ✅ | ◐ | ✅ | Sidebar filter matches title, folder and branch only; no find in the transcript (U16) |
| 20 | Terminal | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Per chat folder; it swallows the pane chords (U8) |
| 21 | Preview and browser | ✗ | ✅ | ✅ | ✅ | ✗ | ◐ | Planned "later" |
| 22 | Memory and context meter | ✗ | ✅ | ◐ | ✅ | ◐ | ◐ | `ContextUse` events reach the transcript model and are dropped (U5) |
| 23 | Cost and usage | ✗ | ◐ | ◐ | ✅ | ✅ | ✅ | `Usage` events dropped the same way (U5) |
| 24 | Keyboard-only use, rebinding | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Chords in every keymap, `Ctrl+/`, region cycle; gaps U8, U10 |
| 25 | Accessibility | ◐ | ◐ | ◐ | ✅ ? | ? | ? | Name sweeps and roles tested (Pauta audit); not tried with a screen reader |
| 26 | Subagents, side sessions | ✗ | ✅ | ✅ | ✅ | ? | ◐ | Planned "later" |
| 27 | Prompt queue and steering | ✗ | ✅ | ✅ | ✅ | ? | ✅ | The composer refuses to send while a turn runs (`AdeComposer.java:151`) |
| 28 | Export and share | ✗ | ◐ | ◐ | ◐ | ◐ | ◐ | Copy per entry only |
| 29 | Real IDE one click away | ✅ | ✗ | ◐ | ✅ | ✅ | ✅ | Every file, line and hunk opens the IDE; Show IDE window; one chat in both windows |
| 30 | Any ACP agent | ✅ | ✗ | ✗ | ◐ | ✅ | ✅ | Editora Agent, Claude Code CLI, external ACP agents |

### Ranked gaps (by user value)

1. **The composer (rows 11, 12, 27):** @-mentions and attachments, the agent's slash commands, prompt history, and a
   queue or steer while a turn runs. Every other product has most of these, and this is the box the user types into all
   day. The IDE panel already has mentions, attachments and slash commands, so this is mostly reuse.
2. **Context and cost (rows 22, 23):** a context meter and the session's usage. The events already arrive.
3. **Find in the transcript and search across sessions (row 19).** Every other product has at least one.
4. **Plan approval as one card (row 6)** with the plan in the transcript (U2).
5. **Effort or reasoning level (row 5)** where the agent offers one (ACP config options).
6. **Projects (row 3):** closed by #2255 once it merges (see section 6).
7. **PR merge and Auto-fix in the ADE (row 9):** today they open the IDE.
8. **Subagents and side sessions, browser preview (rows 21, 26):** large; keep as "later".

Where the ADE leads: hunk-level Keep and Undo with Local History under it, four diff scopes with Mark as reviewed, any
ACP agent in one window, and a real IDE one click from every file, line and hunk.

### What changed at the other products since 2026-12-08

- **Claude Code Desktop:** Accept edits asks before `mv` (v18.57950.2, 2026-12-09); Undo/Redo clear and an auto-archive
  fix that stops worktree files being deleted after a merge (v19.9903.0, 2026-12-10). The docs describe a "Projects"
  coordinator in public beta that fans one conversation out into parallel threads (launch date unverified).
- **VS Code 1.150 (2026-12-09):** sessions resume after a restart; experimental worktree per repository in multi-root
  workspaces and Continue on Web / Mobile; Inbox follow-up detection and priorities (preview). The Local harness goes in
  February 2027.
- **Codex:** no desktop release since 26.1120 (2026-11-23); read-only shared thread links exist (macOS, since
  2026-08-20), so export is partial.
- **JetBrains AI Assistant + Junie:** the AI Assistant help (2026-12-02) says Air in IDEs replaces it, with support
  ending 2027-01-08, while other JetBrains pages dated November say it stays. The Junie plugin is off in 2026.3.
- **JetBrains Air:** no changelog since 2026-12-06. Corrections to the baseline: it does show thinking, has a
  separate-window option, searches conversation text, and shows a context meter and per-session cost. It has no
  checkpoints.

### Uncertain

- **Codex:** the plan-approval UI, @-mentions in the composer, a context meter and a PR button are not in its docs.
- **VS Code:** the accessibility, subagent and cloud rows rest partly on search snippets.
- **JB AIA:** checkpoints are confirmed only in the 2025.3 docs; hooks, subagents, steering and accessibility are unknown.
- **Air:** key rebinding is inferred from the IDE; there is no accessibility statement.
- **CCD:** the key-rebinding changelog entry sits under the third-party-deployments heading; there is no Desktop
  screen-reader statement.

### Sources

- **Claude Code Desktop:** [desktop docs](https://code.claude.com/docs/en/desktop) (sessions, worktrees, modes, diff,
  PR status, prompt box, connectors, shared configuration, cloud, preview, usage, notifications, side questions),
  [changelog](https://claude.com/docs/cowork/claude-desktop-changelog) (rewind, search, rebinding),
  [permission modes](https://code.claude.com/docs/en/permission-modes), [projects](https://code.claude.com/docs/en/claude-projects),
  [memory](https://code.claude.com/docs/en/memory), [remote control](https://code.claude.com/docs/en/remote-control),
  [accessibility](https://code.claude.com/docs/en/accessibility), [sharing](https://code.claude.com/docs/en/share-sessions).
- **Codex:** [long-running work](https://learn.chatgpt.com/docs/long-running-work.md),
  [worktrees](https://learn.chatgpt.com/docs/environments/git-worktrees.md),
  [commands](https://learn.chatgpt.com/docs/reference/commands.md),
  [slash commands](https://learn.chatgpt.com/docs/reference/slash-commands.md),
  [permission modes](https://learn.chatgpt.com/docs/permission-modes.md),
  [auto-review](https://learn.chatgpt.com/docs/sandboxing/auto-review.md),
  [code review](https://learn.chatgpt.com/docs/code-review.md?surface=app),
  [image inputs](https://learn.chatgpt.com/docs/image-inputs.md), [MCP](https://learn.chatgpt.com/docs/extend/mcp.md),
  [hooks](https://learn.chatgpt.com/docs/hooks.md),
  [AGENTS.md](https://learn.chatgpt.com/docs/agent-configuration/agents-md.md),
  [modes](https://learn.chatgpt.com/docs/environments/modes.md),
  [remote connections](https://learn.chatgpt.com/docs/remote-connections.md),
  [notifications](https://learn.chatgpt.com/docs/notifications.md),
  [terminal](https://learn.chatgpt.com/docs/integrated-terminal.md),
  [browser](https://learn.chatgpt.com/docs/browser.md?surface=app),
  [subagents](https://learn.chatgpt.com/docs/agent-configuration/subagents.md),
  [settings](https://learn.chatgpt.com/docs/reference/settings.md), [changelog](https://learn.chatgpt.com/docs/changelog).
- **VS Code:** [Agents window](https://code.visualstudio.com/docs/agents/run/agents-window),
  [approvals](https://code.visualstudio.com/docs/agents/run/approvals),
  [planning](https://code.visualstudio.com/docs/agents/run/planning),
  [review edits](https://code.visualstudio.com/docs/agents/run/review-code-edits),
  [chat overview](https://code.visualstudio.com/docs/chat/chat-overview),
  [MCP](https://code.visualstudio.com/docs/copilot/customization/mcp-servers),
  [hooks](https://code.visualstudio.com/docs/copilot/customization/hooks),
  [AI settings](https://code.visualstudio.com/docs/agents/reference/ai-settings),
  [manage sessions](https://code.visualstudio.com/docs/agents/run/sessions/manage-sessions),
  [session history](https://code.visualstudio.com/docs/agents/run/sessions/session-history),
  [usage](https://code.visualstudio.com/docs/agents/guides/optimize-usage),
  [1.149](https://code.visualstudio.com/updates/v1_149), [1.150](https://code.visualstudio.com/updates/v1_150),
  [1.151 Insiders](https://code.visualstudio.com/updates/v1_151).
- **JetBrains AI Assistant + Junie:** [agents](https://www.jetbrains.com/help/ai-assistant/agents.html),
  [Junie](https://www.jetbrains.com/help/ai-assistant/junie-agent.html),
  [chat](https://www.jetbrains.com/help/ai-assistant/chat-mode.html),
  [cloud agents](https://www.jetbrains.com/help/ai-assistant/cloud-agents.html),
  [MCP](https://www.jetbrains.com/help/ai-assistant/mcp.html),
  [skills](https://www.jetbrains.com/help/ai-assistant/agent-skills.html),
  [action allowlist](https://junie.jetbrains.com/docs/action-allowlist.html),
  [switch to Air](https://www.jetbrains.com/help/ai-assistant/switch-to-air.html),
  [2025.3 chat (checkpoints)](https://www.jetbrains.com/help/ai-assistant/2025.3/ai-chat.html),
  [licensing](https://www.jetbrains.com/help/ai-assistant/licensing-and-subscriptions.html).
- **JetBrains Air** (pages under `https://www.jetbrains.com/help/air/`):
  [about](https://www.jetbrains.com/help/air/about-air.html),
  [start a session](https://www.jetbrains.com/help/air/air-in-ides-start-a-session.html),
  [manage sessions](https://www.jetbrains.com/help/air/air-in-ides-manage-sessions.html),
  [interact with the agent](https://www.jetbrains.com/help/air/air-in-ides-interact-with-the-agent.html),
  [key concepts](https://www.jetbrains.com/help/air/air-in-ides-key-concepts.html),
  [settings](https://www.jetbrains.com/help/air/air-in-ides-settings.html),
  [extend capabilities](https://www.jetbrains.com/help/air/air-in-ides-extend-agent-capabilities.html),
  [permission modes](https://www.jetbrains.com/help/air/permission-modes.html),
  [commands](https://www.jetbrains.com/help/air/commands.html),
  [undo changes](https://www.jetbrains.com/help/air/git-undo-changes.html),
  [changelog 2026-11-22](https://www.jetbrains.com/help/air/changelog-2026-11-22.html).

## 3. UX/UI

**How it was run.** `mvn javafx:run` with `--ade` on Xvfb (1600 × 1000, Prism `sw`, no window manager), JDK 25, a
fresh `EDITORA_CONFIG_DIR` in a scratch folder, driven by `xdotool`. The agent was the test suite's `FakeAcpAgent`
(scenario `ok`) set as the Claude Code command, so replies read `PROMPT[[…]]` and `ANSWER:…`: judge the frames around
them, not the text. The project was a two-file scratch Git repository, `calc`. The screenshots are cropped to the ADE
window (1280 × 800, its default size). With no window manager there are no title bars, and dialogs show without a frame.

### Flows walked

| Flow | Result | Shots |
|---|---|---|
| First launch with `--ade` | Keymap card, empty state, Diff pane open on nothing. AI is off by default and nothing says so until a prompt fails (U1) | 01, 02 |
| New session in a project, worktree on | Dialog with folder, worktree name and base, agent, model, mode, first prompt; worktree cut from `main`; trust asked for the worktree folder (U6) | 03, 04 |
| A turn that writes a file | Header `main → agent/fix-div +1 −9`, the turn line, the recap with Review and Undo, the Diff pane hunk | 05 |
| Diff review, Keep and Undo | Hunk Undo puts the file back, with Undo in the status bar; header counts stay stale (U7) | 06 |
| Permission prompt | Card with four scopes, keys hint; `Ctrl+Alt+Y` from the composer answers it | 07 |
| Mode and model change | Chips and the `Ctrl+Alt+.` picker work; an id the agent did not list shows raw (U13) | 16 |
| Plan approval | Pinned "Plan ready for review" bar and an "Allow this?" card for the same decision; Implement works (U2) | 08, 09, 10 |
| Rewind | Context menu only; dialog clear on what goes back; prompt returns to the composer (U10) | 11, 12 |
| Split view | `Ctrl+Alt+\`; both sides work; with a side pane at the default size the composers are squeezed (U3) | 13 |
| Side panes | All eight open from the stripe and `Ctrl+Alt+1…8`; the Terminal pane keeps the chords (U8); small wording issues (U14) | 14 |
| IDE ↔ ADE | Show IDE window opens the project (not the chat's worktree, U12); `Ctrl+Alt+A` in the IDE returns | 15 |
| Session menu | Complete, grouped into submenus, chords shown | 17 |
| Idle release and resume | A hidden chat's agent exited 9½ minutes after it left the screen (the shown chat's stayed); opening it shows "The agent was stopped while the session was idle…", and a prompt resumed exactly one new agent | 18 |
| T1, live | With that chat waiting on a permission, clicking the other chat bounced straight back: "Moved on to "#plan Write the README", which is waiting on you." | 19 |
| Quit and relaunch | `Ctrl+Q` asks "Quit Editora?" (Cancel default) and says nothing of the two running agents; every agent exited; `ade-state.json` kept the pane. Relaunch shows the last chat as a title card with Open and starts no agent; its transcript cannot be read until its agent runs (U17) | 20 |
| PR pane | No remote in the scratch repository, so only "no remote" and a disabled Open PR (the 2026-12-10 re-check walked it with a remote) | 14 |

### What works well

- **The worktree header** (`calc main → agent/fix-div +1 −9`, Review, Branch ▾) says where the work is and what it
  changed in one line, closer to Air's header than to Claude Code Desktop's.
- **Hunk Keep and Undo** with an Undo of the Undo in the status bar, and the four diff scopes. No other product has
  both hunk actions and scopes in one pane.
- **Permission cards** answer from the keyboard (`Ctrl+Alt+Y` from the composer), name what a remembered answer covers,
  and keep the composer focused.
- **Rewind** puts the prompt back in the composer and marks the rewound turns, and its dialog says what goes back and
  that the agent keeps its context.
- **The keymap card on an ADE-only first launch**, and chords in the menus, the palette and `Ctrl+/`.
- **Idle release** stops a hidden chat's agent after 10 minutes, keeps the shown one, says so in the chat, and a prompt
  resumes exactly one agent.

![New session dialog](images/ade-review-2026-12-10/03-new-session-dialog.png)
![A turn that changed a file](images/ade-review-2026-12-10/05-turn-with-diff.png)
![Session menu](images/ade-review-2026-12-10/17-session-menu.png)
![A chat released while idle, before it resumes](images/ade-review-2026-12-10/18-released-chat.png)

### Findings

Severity: **High** blocks or misleads on a main flow; **Medium** costs real time or trust; **Low** is polish.

#### U1 (High). A first launch with AI off creates the session and drops the prompt, with only a status line to say why

![First launch](images/ade-review-2026-12-10/01-first-launch.png)
![After Start with AI off](images/ade-review-2026-12-10/02-ai-off-new-session.png)

- **Seen:** a fresh config has AI and the AI Agent off. The empty state, the New session dialog and Start say nothing.
  After Start, the chat "hello" is in the sidebar, the prompt sits unsent in the composer, and the status bar says
  "AI Agent is disabled (enable it in Settings → AI Agent)". The ADE has no Settings: the user must find Show IDE window,
  then Settings, then two switches.
- **Others:** Claude Code Desktop and Codex start with sign-in and have nothing to switch on; VS Code shows a setup view
  in the chat panel; Air asks for the agent and its sign-in on the first session.
- **Fix:** when AI or the agent is off, the empty state and New session show one card: "AI is off in Editora" with a
  **Turn on AI** button (the two settings, written as the IDE's switch writes them) and a line on what it sends where.
  Refuse Start until then rather than creating a chat that cannot run. Size S.

#### U2 (Medium). Plan approval shows two controls for one decision, and the plan itself is not in the transcript

![Plan approval](images/ade-review-2026-12-10/08-plan-approval-two-controls.png)
![Plan pane](images/ade-review-2026-12-10/09-plan-pane-contradiction.png)
![After Implement](images/ade-review-2026-12-10/10-after-implement.png)

- **Seen:** for Claude Code's ExitPlanMode request, the pinned bar shows "Plan ready for review" with Implement /
  Approve only / Reject / Open plan, and the transcript shows an "Allow this? Ready to code?" card with the agent's three
  options. Both answer the same question. The plan's text is in neither: it is in the Plan pane, under "The plan the
  agent asks you to approve", above an empty list saying "No plan in this turn. When the agent sends one, its tasks show
  here." After Implement the Plan pane is empty, so the approved plan cannot be read again, and the answered card still
  says "Allow this? … Allowed".
- **Others:** VS Code ends `/plan` with one Review Plan card (Implement, Approve only, Autopilot, Reject, Open Full
  Plan); Claude Code Desktop shows the plan in the transcript and takes inline comments in its Plan pane.
- **Fix:** one plan card in the transcript: the plan rendered as Markdown (folded past N lines), the four actions with
  chords, and a comment box; the agent's own options go under "More" for agents that offer others. Keep approved plans in
  the Plan pane ("Approved plan, turn 4"). Rename the task-list empty state ("No task list in this turn"). Size M.

#### U3 (Medium). Split view at the default window size squeezes both composers

![Split view with a pane](images/ade-review-2026-12-10/13-split-view-squeezed.png)

- **Seen:** at 1280 × 800 with a side pane open, each side is about 320 px. The agent label reads "Claude …", the mode
  chip "Mod…", the model chip is empty, and **Send shows "…"**. The right side's header drops Review. The re-check's N3
  found the Diff pane's scope bar cut in the same layout.
- **Others:** Claude Code Desktop dims the unfocused side and keeps one prompt box; VS Code tiles sessions and keeps a
  minimum width per tile.
- **Fix:** below a side width, fold agent, model and mode into one "Claude Code · Model One · Code ▾" chip and keep
  Send whole; or hide the side pane while the split is on at this size, and say so. Size S.

#### U4 (Medium). The composer has no @-mentions, attachments, slash commands, history or queue

- **Seen:** the composer is a text area, agent label, two chips and Send. While a turn runs, Send is Stop and Enter does
  nothing (`AdeComposer.java:151`). The user guide says so ("The ADE's composer has neither yet").
- **Others:** all five have @-file mentions (Air also `@commit:`, VS Code symbols), image or file attachments, a `/`
  menu with the agent's commands, ↑ for the last prompt, and (except AIA, unknown) a queue or steer.
- **Fix:** reuse the IDE panel's pieces: `AgentPanel`'s mention source and chips, its attachment reading (the ADE
  place's `attachments` returns an empty list today, `AdeChatPlace.java:180-183`), the slash source over
  `AgentSession.agentCommands`, and the prompt history.
  Then a queue: a prompt sent while a turn runs waits in a row above the composer with Edit, Send now and Remove. Size M
  (mentions, attachments, slash, history), M (queue).

#### U5 (Medium). No context meter and no usage in the ADE

- **Seen:** `AgentSession.onUsage` adds `Usage` and `ContextUse` events (`AgentSession.java:1044-1050`), and the ADE
  transcript drops both (`AdeTranscript.java:419-420`). [ade-transcript.md](ade-transcript.md) says the header and
  composer show them; neither does.
- **Others:** Claude Code Desktop has a context card with a per-category view and a usage ring; VS Code shows working
  time and output tokens; Air shows a context meter and a per-session cost.
- **Fix:** a small context ring in the composer row (tooltip: used / size) and the session's usage in the header's
  overflow or the session detail; warn at 80 %. Size S.

#### U6 (Medium). Each new worktree asks for trust again when the project itself was never trusted

![Trust asked for the worktree](images/ade-review-2026-12-10/04-trust-per-worktree.png)

- **Seen:** two worktree sessions on `calc` asked "Trust the folder "calc-agent-fix-div"?" and then
  "calc-agent-docs". A worktree inherits trust only when the project folder is already trusted
  (`AdeWorktreeFlow.java:117`, `:383`), and the question never offers to trust the project.
- **Others:** Claude Code Desktop and Codex trust the repository, and worktrees come with it.
- **Fix:** for a worktree of an untrusted project, ask once about the project ("Trust "calc" and its agent
  worktrees?"), trust the project, and let the existing inheritance do the rest. Size S.

#### U7 (Low). The header's +N −M stays stale after a hunk Undo or a rewind

![After hunk Undo](images/ade-review-2026-12-10/06-hunk-undo-stale-header.png)

- **Seen:** after the hunk Undo (and again after the rewind) the file was back to its base, the Diff pane said "The
  worktree has no change against its base", and the header kept `+1 −9` until a later refresh (a focus change). The
  turn line also keeps "1 file changed +1 −9", which is history and fine.
- **Fix:** after a put-back from the Diff pane or Rewind, refresh the header as `AdeHeaderActions.wentBack` does after
  a way back. Size S.

#### U8 (Medium for keyboard-only use). The Terminal pane keeps the window's chords

- **Seen:** with the focus in the Terminal pane, `Ctrl+Alt+5…8` went to the shell, and the panes did not change.
  Leaving needs `Shift+Esc` or `Alt+PgDn` first. The guide mentions the escape; nothing on screen does.
- **Others:** VS Code sends a list of commands past the terminal (`terminal.integrated.commandsToSkipShell`), including
  the views and chat; JetBrains terminals pass IDE actions by default.
- **Fix:** let the ADE's own chords (`tool.ade*`, `ade.*`, `agent.permission.*`, `ade.toggleSplit`) through the
  terminal, with a setting for the list (VS Code's model). Check the IDE's Terminal tool window for the same trap in
  the same change. Size S.

#### U9 (Low). Permission cards: loud Reject, no reason, answered cards stay full height

![Permission card](images/ade-review-2026-12-10/07-permission-card.png)

- **Seen:** Reject is a solid red bar as heavy as Allow once; the command shows twice (title and code); the footer
  "Agent: Allow, Allow for This Session and Reject answer from anywhere." is hard to parse; an answered card keeps its
  full height with "Allowed" at the bottom; there is no way to reject with a reason.
- **Others:** Claude Code's prompt has "No, and tell Claude what to do differently"; Air's question form has Other and a
  note; VS Code's card has Skip.
- **Fix:** Reject as a quiet button with a reason field that becomes the next prompt; show the command once; fold an
  answered card to one line ("✓ Allowed once: git status"); footer "Ctrl+Alt+Y allows, Ctrl+Alt+X rejects, from any
  window". Size S.

#### U10 (Low). Rewind is hard to find and its dialog speaks protocol

![Rewind dialog](images/ade-review-2026-12-10/11-rewind-dialog.png)
![After rewind](images/ade-review-2026-12-10/12-after-rewind.png)

- **Seen:** Rewind to Here is only in the prompt card's context menu and the Session menu; nothing shows on hover. The
  dialog lists files by absolute path and says "because ACP has no way to take them back". There is no "edit and
  resend" from a prompt.
- **Others:** Claude Code Desktop shows Rewind on the message (and Esc Esc); VS Code has checkpoints on each request.
- **Fix:** a hover/focus "↶" button on the prompt card; project-relative paths; "The agent still remembers these turns;
  your next prompt tells it what was put back."; Edit (rewind and put the prompt back, which it already does) as the
  button's name. Size S.

#### U11 (Low). Empty states: a pane open on nothing, an unbuilt welcome

- **Seen** (shot 01): on first launch the Diff pane is open with an empty scope bar, an empty combo and a disabled Send
  Comments. The sidebar's "No sessions yet" sits mid-height against the left edge. The design's first-run screen
  (recent projects 1–9, agents found on this machine; [ade-ui-design.md](ade-ui-design.md) screen 6) is not built, so a
  first session always starts from a folder field.
- **Fix:** hide the side pane until a chat is shown (or show the pane's own empty state without controls); centre the
  sidebar text; add detected agents to the empty state. With #2255 the sidebar lists the IDE's projects under All
  projects, so it is empty only when the IDE has none; the first-run screen is still not built. Size S.

#### U12 (Low). The window title and Show IDE window follow the launch project, not the chat

![Show IDE window](images/ade-review-2026-12-10/15-show-ide-window.png)

- **Seen:** launched with `--project calc`, the title read "calc · hello" while the chat shown had no project. With a
  worktree chat shown, Show IDE window opened `calc`, not the chat's worktree.
- **Fix:** title from the shown chat ("hello — No project"); Show IDE window opens the shown chat's folder, with the
  project one row away in its menu. Size S.

#### U13 (Low). Mode and model wording

![Mode picker](images/ade-review-2026-12-10/16-mode-picker.png)

- **Seen:** after Implement the agent switched to a mode id it had not listed, and the chip shows the raw id
  `default`. The picker's descriptions ("asks first", "edits", "refused") are terse, and the model menu drops the
  agent's descriptions ("fast", "careful"). There is no effort or reasoning level.
- **Fix:** show an unlisted id as "Agent mode (default)"; use the agent's descriptions in both menus; an effort chip
  when the agent offers a config option of that category. Size S.

#### U14 (Low). Pane wording

![Panes](images/ade-review-2026-12-10/14-panes.png)

- **Files:** after the rewind put the file back, the header still says "Changed by the agent in this chat: 1 (marked…"
  (cut off), and `src` keeps its dot.
- **Problems:** "No problems in the files this chat changed (1)." and "No problems." say it twice.
- **Diff, no session:** "This session keeps no agent changes." for a chat with no project is unclear; say "This chat
  has no project folder, so there is nothing to diff."
- **Run / Test:** no way to start a run from the pane ("The agent's runs show here as they go"); a Run tests button
  that asks the agent is the obvious next step.
- **Size:** S.

#### U15 (Low). The user docs are behind the code

- [user-docs/guide/ade.md](../user-docs/guide/ade.md) "Not there yet" lists Mark as reviewed (#2199), the first-start
  keymap choice and keeping the computer awake (#2225), which are built.
- [docs/subsystems/ade.md](subsystems/ade.md) "In flight" lists the merged M3–M5 items and says the PR pane is a
  placeholder; the side-panes section says the same.
- [ade-transcript.md](ade-transcript.md) "What it shows" says the header and composer show usage and the context
  meter (U5).
- [ade-sessions.md](ade-sessions.md) says keep-awake has no setting to turn it off; that is still true and worth a
  setting.
- **Size:** S.

#### U16 (Low). No find in the transcript, no search across chats

- **Seen:** the sidebar filter matches title, folder and branch (`AdeSessionList.java:526`; #2255 adds the project's
  name), not what was said; `Ctrl+F` in the
  transcript does nothing. [ade-transcript.md](ade-transcript.md) planned FIND-01/02 for M3.
- **Others:** all five can find in a chat; Claude Code Desktop, Codex, VS Code and Air search across sessions,
  including text.
- **Fix:** the IDE's find bar over the transcript's text; then a "Search chats" that reads the `sessions/<id>.jsonl`
  logs off the FX thread. Size M.

#### U17 (Medium). A closed chat cannot be read without starting its agent

![After relaunch](images/ade-review-2026-12-10/20-relaunch-preview.png)

- **Seen:** after a relaunch (or for any chat not open in this window) the middle column shows a title card: title,
  age, folder and Open, "Opening resumes its agent, which starts a process." The plan's `sessions/<id>.jsonl` transcript
  log is not written (`SessionCatalog.java:125`: "Nothing writes it yet"), so there is nothing to show without the
  agent, and the agent may not replay it (the user guide's "A resumed chat shows no earlier turns").
- **Others:** Claude Code Desktop, Codex, VS Code and Air all open a past session's transcript at once and resume
  only when you send.
- **Why it matters beyond reading:** search across chats (U16), export (matrix row 28) and a stable Rewind after
  resume all need the log.
- **Fix:** write the transcript events to `sessions/<id>.jsonl` through `SecretRedactor`, as the plan says, on the
  catalog's write chain; show a closed chat read-only from it, with Open (or the first prompt) resuming. Size M.

#### Smaller notes

- The session title is the first prompt as typed; Claude Code Desktop and Codex write a short title. A title from the
  agent (or the first line, cleaned) would read better in the sidebar.
- The Diff pane is unified-only with no syntax colour; Keep and Undo are small text buttons.
- The sidebar's ages do not tick: "hello" read "3 minutes ago" for a quarter of an hour, until the list was rebuilt.
- "Quit Editora?" could say what quitting stops ("2 agents and 1 terminal will be stopped").
- The mode and model menus open below the composer, which sits at the window's bottom edge; on a short screen they
  can open off-screen (seen here past the window's edge).

## 4. Code findings

**Scope.** `ade/AdeController`, the `ui/Ade*` classes, `ui/AgentSession`, `session/`, the parts of `agent/` and
`claudecli/` the ADE drives, and the `Ade*` tests, at `98617fa82`. The review was read-only: three parallel passes
(lifecycle, worktrees and PR, transcript and panes), each finding traced end to end, and the High and Medium ones
checked again for this document. Closed items of the earlier reviews were skipped; those still open are listed at
the end of this section.

**Counts (new):** 1 High, 9 Medium, 30 Low. **Still open from earlier reviews:** 8 Low.

IDs: **L** lifecycle (sessions, catalog, processes), **W** worktrees, ways back, diff and PR, **T** transcript and
panes.

### High

#### T1. Showing a chat can make the ADE jump to another chat

- **Where:** `src/main/java/com/editora/ui/AdeSessions.java:992-1014` (`followBusy`), `AdeAttention.java:115-128`
  (`answered`), `session/TranscriptModel.java:98-107` (`attach` replays kept entries) and `:169-178`
  (`settlePermission` keeps the `PermissionSettled`).
- **Cause:** `followBusy` attaches a view with `model.attach(follow)`, which first replays the history. Every answered
  request in it is a kept `PermissionSettled` with an option id, and the view posts
  `Platform.runLater(() -> attention.answered(chat))` for each. When they run, the chat is shown, has nothing pending,
  and auto-advance is on (the default), so `answered` selects the next chat waiting on you.
- **Failure scenario:** chat A allowed one tool call earlier today. Chat B now waits on a permission. Click A (or
  `Ctrl+1…9`, or Open): A shows for a frame, then the ADE selects B and says "Moved on to B". While any chat waits, a
  chat with any answered request in its history cannot be read.
- **Fix:** ignore events while `attach` replays (a `replaying` flag around `model.attach(follow)`), so only a request
  settled live advances. **Size S.** **Test gap:** `AdeAttentionFxTest` has no "show a chat with an answered request
  while another waits" case.
- **Reproduced live:** with the docs chat waiting on a permission, a click on the fix-div chat (which had answered one
  earlier) bounced back to the docs chat at once.

![T1 live: the click on fix-div bounced back](images/ade-review-2026-12-10/19-t1-jump-on-show.png)

### Medium

#### T2. Every chat switch reads git and the PR for the chat being left

- **Where:** `AdeSessions.java:999-1004`; `AdeSessionHeader.java:248-287`; `AdePrWatch.java:140-149, 182-205`.
- **Failure scenario:** the replay above also sends the kept `Busy(false)`, which runs `sideHeader.refresh()` and
  `pr.turnEnded(chat)` before `header.show(B)` and `prWatch.follow(B)`. Switching from A (a worktree of a large repo)
  to B starts a diff of A against its base and two git calls for A's PR watch; B's `+N −M` waits for A's diff to end.
  Walking the list with `Ctrl+Shift+]` queues one useless diff per step.
- **Fix:** the same replay guard as T1. **Size S.**

#### T3. A streaming reply is parsed and rebuilt whole every 120 ms

- **Where:** `AdeTranscript.java:663-699` (`renderReply`, `land`), `:714-731`; compare `AgentPanel.java:1716-1760`,
  which keeps settled blocks (`AgentStreamSplit`) and rebuilds only the tail.
- **Failure scenario:** an agent writes a 60,000-character answer with code blocks over a minute (~500 ticks). Each
  tick parses the whole reply off FX and then rebuilds every node of it on the FX thread (highlighting, tables), so the
  work is O(n²) over the stream and typing in the composer stutters as the reply grows. The IDE panel does not do this:
  a perf regression against the panel the ADE reuses.
- **Fix:** reuse `AgentStreamSplit` (settled blocks kept, tail-only parse and final parse). **Size M**, with a perf A/B.

#### T4. Tool output is outside the transcript's memory bound

- **Where:** `session/TranscriptEvent.java:86-91` (`ToolCall.chars()` counts the title only); `TranscriptModel.java:301-317`
  (`keep` appends every update); `AdeTranscriptEntry.java:316-351, 370-384`; `AcpJson.java:573-577` (20 KB output, 20
  diff previews).
- **Failure scenario:** a day-long chat with 1,500 tool calls carrying 10–20 KB of build or test output keeps 15–30 MB
  beyond the documented 1,000,000-character bound, per chat, for every chat the ADE holds. Scrolling back to an evicted
  tool card replays all of its updates.
- **Fix:** count output and diff lines in `chars()`; keep a call's merged last state instead of every update.
  **Size S.**

#### W1. A way back can commit and land, or push, work the user was not shown

- **Where:** `AdeHeaderActions.java:164` (Push is allowed while a turn runs); `AdeWaysBackFlow.java:116-149` (no busy
  check after the question), `:171` (Push commits first); `AdeWaysBack.java:288-302` (`land` re-plans and lands what is
  there now); Send stays open while a way back runs (`AdeSessions.java:1433` blocks it only for a hand-off).
- **Failure scenario A:** a turn has written 2 of the 5 files it will change. Branch ▸ Push… says "2 uncommitted files
  are committed first"; Yes runs `git add -A` and `commit --no-verify` mid-turn and pushes a half-made change. The agent
  writes the other 3 files on top of a commit it did not make.
- **Failure scenario B:** Merge into main…; while the plan is worked out, the user sends a prompt. The question shows N
  commits and M files; Yes → `land` re-plans, captures the turn's files as they are now and moves `main` to them.
- **Fix:** refuse Push with uncommitted files while a turn runs (or push commits only); check busy again after the
  question; in `land`, refuse when the branch head or the uncommitted set differs from what was confirmed; hold Send
  while a way back runs for that chat. **Size S.**

#### W2. On GitHub, a new chat can adopt an old merged PR of a reused branch name and archive itself

- **Where:** `AdePrWatch.java:241-248` (adopts a PR of any state when `prNumber == 0`; merged → archive);
  `github/GhCli.java:154-171` (`gh pr view` with no argument returns the branch's PR in any state);
  `AgentWorktrees.java:59-71` and `AdeWorktrees.java:149-160` check local branches only.
- **Failure scenario:** "Fix flaky parser test" made `agent/fix-flaky-parser-test`, opened #12, merged, was archived
  and its branch deleted. Weeks later a new session with the same first words gets the same branch name. When it is
  shown, `gh pr view` answers #12 (MERGED): the record adopts it and the new chat is archived and its agent stopped. A
  closed old PR is adopted too, and Open PR then refuses ("already has #12"). GitLab is not affected (`state=opened`).
- **Fix:** with no PR in the record, adopt (and archive on) only an open PR, or one created after the record; treat a
  remote `agent/<name>` as taken when naming. **Size S.**

#### L1. Deleting a chat in the IDE's Chats list leaves the ADE's live agent running

- **Where:** `AgentCoordinator.java:1483-1499` (`deleteChat` has no "runs elsewhere" check); `AdeSessions.java:326-359`
  (`listed` never lets go of a chat whose record is gone).
- **Failure scenario:** the ADE runs chat C on project P; in the IDE window on P, Chats ▸ C ▸ Delete…. The record and
  the agent's log go; the ADE row disappears, but C's `AgentSession` stays in `chats` and its agent process runs on. Mid
  turn, it keeps editing files with no UI showing it, until the idle release or the window closes. (The reverse
  direction is guarded since round 1.)
- **Fix:** refuse or ask in `deleteChat` when the chat runs elsewhere; in `listed`, let go of chats whose record
  vanished. **Size S.**

#### L2. A Claude Code CLI chat shows its whole conversation twice after an idle release and resume

- **Where:** `AgentSession.java:598-626` (with `keepShown`, the transcript is cleared only when the agent
  `loadsSessions()`); `claudecli/ClaudeCodeAgent.java:320` (`loadSession: false`) and `:353-355` (a resume replays the
  stored conversation); `AdeSessions.java:1108-1114`.
- **Failure scenario:** a Claude Code CLI chat sits unseen for 10 minutes and is released. Open it: `session/resume`
  replays every prompt, reply and tool call below the kept transcript, so everything shows twice, and the replayed
  prompts become new turns, so Rewind to here numbers are off. `FakeAcpAgent` replays nothing on resume, so
  `AdeIdleReleaseFxTest` cannot see it. (Checked again for this document; the 2026-12-10 re-check walked idle release
  with the fake agent only.)
- **Fix:** have the wrapper report that it replays (or treat `claudeCli()` as replaying in `resume`), and add a fake
  agent scenario that replays on `session/resume`. **Size S.**

#### L3. The idle release drops a waiting plan's Implement and Approve only

- **Where:** `AdeIdleAgents.java:44-49` (a plan waiting in plan mode counts as releasable); `AgentSession.java:1494-1497`
  (`dispose` empties the modes); `AdeTurnCards.java:419-447` (the plan wait is worked out from the live modes).
- **Failure scenario:** a turn ends in plan mode with "Plan ready for review" (the in-plan-mode path, no permission
  request). Ten minutes on another chat release it; coming back, the card has no Implement, Approve only or Reject, and
  the `ade.plan.*` commands say there is no plan. The only way on is to type a prompt and switch the mode by hand.
- **Fix:** keep the plan wait in the transcript model (an event), or count a waiting plan as "needs you". **Size S.**

#### L4. Closing the ADE while a worktree is made or restored still starts the chat

- **Where:** `AdeWorktreeFlow.java:105-124, 323, 339` (callbacks with no disposed check); `AdeSessions.java:1286-1292,
  1326-1364`; `AdeChatOwner.java:93-95` (`dispose` shuts the `ade-agent-lifecycle` executor).
- **Failure scenario:** New session with a worktree on a large repo, Start, then close the ADE while `git worktree add`
  runs. The callback adds the record, writes WORKING, and `spawnClient` submits to the shut-down executor:
  `RejectedExecutionException` on the FX thread, a record stuck on Working until the next launch, and for the Editora
  Agent a folder-services lease held until quit (its language servers stay up).
- **Fix:** return from `startIn` and the restore callbacks once disposed, and say what was left (the new worktree).
  **Size S.**

### Low

| Id | Where | What | Fix |
|---|---|---|---|
| L5 | `claudecli/ClaudeCodeAgent.java:128-133, 1235-1250` | The `claude` processes are not tracked in `ProcessRegistry` (every `ProcessAcpTransport` agent is): not reaped after a crash, not in the Activity view, stopped racing JVM exit at quit. | Track as `ProcessKind.AGENT`. S |
| L6 | `AdeSessions.java:1832-1849` | Archive (one key in the sidebar) ends a running turn without asking; closing the window asks. Tested as intended, so a design call. | Ask when the chat works. S |
| L7 | `WindowManager.java:2280-2291`, `WindowLifecycle.java:185-196` | Quit asks about running ADE turns only when no IDE window is open; the docs say Quit never asks. | Pick one rule. S |
| L8 | `SessionCatalog.java:321-336, 372-382`, `SharedConfig.java:1463-1479` | Catalog write failures reach only the log; a failed first open is cached, and New session then says "still loading" for good. | Echo once per run; retry the open. S |
| L9 | `AdeNewSessionDialog.java:273-282, 391-402`, `AdeWorktrees.java:99-109` | Each keystroke in the folder field runs `Files.isDirectory` and a `.git` walk on the FX thread; a slow mount stalls typing. | Debounce, check off FX. S |
| L10 | `AdeSessions.java:815-839` | When the chat's own dead session is dropped because an IDE window runs it, `panes.chatsChanged()` is not called and a parked split side is not re-shown. | As `ideWindowClosed` does. S |
| L11 | `AdeSessions.java` (2,584 lines), `AgentSession.java` (1,541) | L1, L4 and L10 all sit in `AdeSessions`' open, close and let-go paths. | Next split: an `AdeChatLifecycle` (open, resume, send, let go, dispose) behind one disposed guard. M |
| W3 | `AdeDiffPane.java:356-385, 511-601` | After a chat switch the previous chat's hunk rows stay actionable until the new reading lands; K/U then act through the new chat's session. | Clear or ignore K/U while reading after a switch. S |
| W4 | `AdeWorktreeFlow.java:225-316` | The worktree cap ignores IDE windows on a victim's worktree, does not re-check after its question, and does not say which victims hold uncommitted files or unpushed commits (all are kept in snapshots). | Same checks and words as `offerRemoval`. S |
| W5 | `AdeHeaderActions.java:310-313`, `AdeSessions.java:1934-1970`, `AdeWorktreeSnapshots.java:122-124` | Snapshot refs left unnamed after Hand off back or deleting an archived chat; a second snapshot for one session overwrites the first; nothing prunes them. | Name them; create-only `update-ref`. S |
| W6 | `AdeWorktrees.java:302-307` | Removing a worktree deletes its ignored files (`.env`, local data); the "clean" question reads as nothing at stake. | Count and name ignored files. S |
| W7 | `AdeWorktreeFlow.java:158-173`, `AdeSessions.java:1036-1055` | No in-flight guard: a chat can be reopened while its worktree is being removed, or opened twice during a restore. | A per-record "worktree busy" set. S |
| W8 | `AdeWorktrees.java:293-301` | Removal runs git in the parent of `--git-common-dir`; in a bare-repository layout every removal fails (safely). | Pass `--git-dir`. S |
| W9 | `AdeRewind.java:302-310, 330` | When some files fail to go back, every rewound turn is still marked rewound, and the failed files cannot be retried. | Mark only what landed. S |
| W10 | `AdeWorktreeSnapshots.java:210-217` | A restore after the branch moved elsewhere comes back detached, silently; every way back then refuses. | Say so and offer to check out the branch. S |
| W11 | `AdeWaysBackFlow.java:197-216`, `AdeWaysBack.java:350` | The Push question gives a count of the files it commits first, not their names; with `--no-verify` an agent-made `credentials.json` can be pushed unseen. | Name them; reconsider `--no-verify`. S |
| W12 | `AdeDiffPane.java:388-403, 607-666, 691-754` | Perf: while shown, every settle re-reads and re-diffs every changed file, each read through an FX round trip, up to 500 files. | Size and mtime first; read buffers only for open files. S |
| W13 | `AdeWorktreeFlow.java:67-70`, `WindowManager.java:2137-2147` | The IDE-window check before removal matches the exact folder only, not a module inside the worktree. | `startsWith`. S |
| W14 | `AdeWorktrees.java:169-173` | Two New sessions with the same words at once: the second fails as "branch exists" instead of taking `name-2`. | Retry `place` once. S |
| T5 | `AdeTurnCards.java:419-435, 608-640` | A plan rejected in plan mode comes back as "Plan ready for review" each time the chat is shown again. | Keep the answered turn per chat. S |
| T6 | `AdeTranscript.java:120, 430` | Mermaid surface keys restart at `ade-1:` per transcript, so chats evict each other's diagrams (about 4 s each to redraw). | A static counter, as the IDE panel has. S |
| T7 | `AdeTerminalPane.java:93-98`, `AdePanes.java:206-216` | The Terminal pane never follows a theme, font or terminal-settings change (documented; the IDE's terminals do). | Re-apply on `settingsApplied`. S |
| T8 | `AdeFilesPane.java:290-317` | A 2,000-entry folder lists by single inserts; each refresh diff is O(n²) on the FX thread. | `setAll` and a hash set. S |
| T9 | `AdePlanPane.java:224-226, 261-271` | A plan update replaces every row and loses the selected task, so a comment goes to the wrong task. | Restore the selection by content. S |
| T10 | `AdeTurnCards.java:205, 737-742` | The wrap-up card's head is a Tab-stop "button" that does nothing when the turn changed no file. | Text role then. S |
| T11 | `AdeTranscriptEntry.java:52-66`, `AdeTranscript.java:158-164` | Reply, tool, line and failure card menus have no keyboard way in (MENU-09); only prompts do. | A transcript cursor or a "Copy entry…" picker. M |
| T12 | `AdeTranscriptEntry.java:214-216` | `Reply.rendered` keeps a second copy of each reply's text, for tests only. | Keep a length. S |
| T13 | `AdeRunTestPane.java:148-153, 218-277` | Run / Test redraws the whole run every pulse while a run goes (up to 1,000 rows). | Throttle; skip equal rows. S |
| T14 | `AdeTranscriptEntry.java:254-264` | A rebuilt 200,000-character reply lays out its whole text as one Label before its render lands. | A capped preview. S |
| T15 | `AdeTurnCards.java:522-640` | After Implement, Approve only or a sent Reject, the focus stays on a control that was just hidden. | Move it to the composer. S |

### Still open from earlier reviews

All eight are fixed. Seven were fixed by the fix-pass PRs before this table was checked again; K5 was only half fixed
(an entry stayed when the app quit first, and a side pane's or Show IDE's open still listed the worktree) and is
finished in #2280.

| Ref | Where now | What | Status |
|---|---|---|---|
| round 2 S2 | `SessionCatalog.java:363-367` | Load resets WORKING but not NEEDS_YOU: after a crash a chat keeps "!" for a request that died. | Fixed in #2259 (`SessionCatalog.load` resets both; `SessionCatalogTest`) |
| round 2 K4 | `AdeSessions.java:674-710`, `AdeController.java:1054-1080`, `AdePanes.java:423-429` | No try/finally on the close paths: one throwing step leaves agents and terminals alive and, in `closedByUser`, never tells the window manager (an ADE-only app does not quit). | Fixed in #2259 (`CloseSteps` in `AdeSessions.dispose`, `AdeChatLifecycle.stopChats`, `AdeSessionRecords.stop`, `AdePanes`; try/finally in `AdeController`; `AdeLifecycleFxTest`) |
| round 2 K5 | `WindowManager.java:2109-2116` | Open in IDE from a worktree chat adds the worktree to the Projects list for good. | Fixed in #2280: a worktree opens as a temporary, unlisted project (`ProjectManager.createTemporary`, `WindowManager.projectForIde`), gone with its window; #2260 had dropped the entry only when the ADE removed the worktree in the same run |
| round 2 W2 (part) | `AdeWorktreeFlow.java:149, 158` | Archive, then Undo before opening: the removal question still comes and can remove an active chat's worktree (kept in a snapshot). | Fixed in #2260 (`AdeWorktreeFlow.archiveUndone`; `AdeWorktreeSessionsFxTest`) |
| round 2 K2 | `AdeFolderPane.java:124-135` | A refresh for the new folder can coalesce into one queued for the old, then be dropped. | Fixed in #2264 (`refreshSoon` reads the folder followed when it runs; `AdeFolderPanesFxTest`) |
| round 2 K3 | `AdePlanPane.java:151-177` | The unsent plan comment carries over to the next chat. | Fixed in #2263 (each chat's draft kept by its model) |
| round 2 L4 | `AdeProblemsPane.java:120-137`, `ProjectDiagnostics.java:87-103` | `toRealPath` per touched file on the FX thread, every pulse while diagnostics arrive. | Fixed in #2264 (keys worked out once per folder, `ProjectDiagnostics.keyOf`/`ofKey`) |
| round 2 D4 | `AdeTurnActions.java:84-86` | The ADE's turn Undo writes closed files but says "nothing is saved". | Fixed in #2264 (`ade.turn.revertConfirm` in all 11 catalogs; `AgentChangeSetsPerChatFxTest`) |

### Checked and sound

- **IDE-only start:** no `com.editora.ade` class loads and `ade-state.json` is not touched (`AdeClassesNotLoadedTest`);
  the session catalog opens only for the ADE, a first IDE chat, or the lazily built panel. Nothing per frame.
- **Catalog:** one ordered write chain; whole, atomic writes; lock-free reads; a corrupt index is set aside before any
  write; a transcript is deleted only after the index is saved.
- **Resume races:** `dispose` bumps the generation; a late adopt releases the agent; archive, delete or close during a
  resume writes no FAILED; `runsOrStarts` stops a second agent in either direction.
- **Agent processes** (`ProcessAcpTransport`): tracked, killed as a tree on dispose, private folders removed.
- **Worktree removal:** every removal saves a snapshot first (HEAD, index, working tree with untracked files, through a
  scratch index); a failed snapshot stops it; `-D` only for a pushed `agent/…` branch. No path was found that loses
  commits or uncommitted files outright.
- **Ways back mechanics:** built in the object store (`merge-tree --write-tree`, `commit-tree`), base moved by CAS
  `update-ref` or `--ff-only`; conflicts refused before anything moves.
- **Threading:** git, forge and file reads run off the FX thread with generation checks; FX-only state stays on FX.
- **i18n:** every ADE key, literal and built, is in all 11 catalogs; no hard-coded English in the panes.

### Test gaps

One test per finding is named in each finding's fix; the ones that matter most:

1. `AdeAttentionFxTest`: show a chat with an answered request while another waits; it stays shown (T1).
2. A `FakeAcpAgent` scenario that replays on `session/resume` without `loadSession`, and an idle-release test over it
   (L2).
3. `AdeWaysBackFlowFxTest`: Push with uncommitted files while a turn runs is refused; `land` refuses when the branch
   changed after the question (W1).
4. `AdePrFxTest`: with no PR in the record, a MERGED or CLOSED PR for the branch is not adopted (W2).
5. IDE Chats-list Delete of a chat the ADE runs: the agent is disposed (L1).
6. Close the ADE while a slow fake worktree is made: no record, no WORKING, no exception, no lease left (L4).
7. `AdeTranscriptCostFxTest`: nodes built per tick stay bounded by the open block for a long streamed reply (T3);
   `TranscriptModelTest`: large tool output counts toward the bound (T4).
8. Idle release while a plan waits in plan mode (L3); show again after a Reject (T5).

## 5. Fix plan

PR-sized batches against `feat/ade`, in the order recommended. Each lists its findings, the files it touches and an
estimate in focused days (the usual regression test per fix, guard tests, and a perf A/B where a hot path moves). Batches
that touch `AdeSessions` (B1, B4, B6) should go one after another to keep conflicts small; the others can run in
parallel.

| # | Batch | Findings | Main files | Estimate |
|---|---|---|---|---|
| B1 | **Replay guard** | T1, T2 | `AdeSessions.followBusy`, `AdeAttention` | 0.5 d |
| B2 | **Ways back and PR safety** | W1, W2, W7, W11, round 2 W2 (part) | `AdeWaysBack*`, `AdeHeaderActions`, `AdePrWatch`, `AdeWorktreeFlow` | 1.5 d |
| B3 | **Claude CLI resume and processes** | L2, L5; a `FakeAcpAgent` resume-replay scenario | `AgentSession.resume`, `claudecli/ClaudeCodeAgent`, test fake | 1 d |
| B4 | **Lifecycle robustness** | L1, L4, L10, round 2 S2, round 2 K4 (with the panes' half) | `AgentCoordinator.deleteChat`, `AdeSessions`, `AdeWorktreeFlow`, `AdeController`, `AdePanes`, `SessionCatalog` | 1.5 d |
| B5 | **Plan approval, one card** | U2, L3, T5, T9, T15, round 2 K3 | `AdeTurnCards`, `AdePlanApproval`, `AdePlanPane`, `TranscriptEvent` (a plan-wait event), catalogs | 2.5 d |
| B6 | **First run and trust** | U1, U6, U11, U12 | `AdeEmptyStates`, `AdeNewSessionDialog`, `AdeWorktreeFlow` (trust), `AdeController` title, `AdeWindows` | 1.5 d |
| B7 | **Composer parity** | U4 (mentions, attachments, slash commands, prompt history) | `AdeComposer`, reuse from `AgentPanel`, `AdeChatPlace` | 3 d |
| B8 | **Prompt queue / steer** | U4 (queue) | `AdeComposer`, `AdeChatActions`, `AgentSession` | 2 d |
| B9 | **Context and usage; model and mode wording** | U5, U13 (and an effort chip where offered) | `AdeTranscript` (stop dropping the events), `AdeComposer`, `AdeSessionHeader`, `AdeAgentChoices` | 1.5 d |
| B10 | **Transcript perf and memory** | T3, T4, T6, T12, T14 | `AdeTranscript`, `AdeTranscriptEntry`, `TranscriptEvent`, `TranscriptModel` | 2.5 d, perf A/B |
| B11 | **Keyboard and cards** | U8, U9, U10, T10, T11 | `AdeTerminalPane`, `AgentPermissionCard` (ADE side), `AdeTranscript*`, `AdeTurnCards` | 2 d |
| B12 | **Split view at default size** | U3, re-check N3 | `AdeSides`, `AdeComposer`, `AdeSessionHeader`, `AdeController` | 1 d |
| B13 | **Panes: perf and wording** | U7, U14, T7, T8, T13, W3, W12, round 2 K2, L4, D4 | `AdeDiffPane`, `AdeFilesPane`, `AdeRunTestPane`, `AdeProblemsPane`, `AdeTerminalPane`, `AdeFolderPane`, `AdeTurnActions` | 2 d |
| B14 | **Worktree lows** | W4, W5, W6, W8, W9, W10, W13, W14, round 2 K5 | `AdeWorktree*`, `AdeRewind`, `WindowManager` | 1.5 d |
| B15 | **Lifecycle lows and decisions** | L6, L7, L8, L9 | `AdeSessions`, `WindowManager`, `SessionCatalog`, `AdeNewSessionDialog` | 1 d |
| B16 | **Transcript log, find and search** | U17, U16 | `session/` (write `sessions/<id>.jsonl` through `SecretRedactor`), `AdeEmptyStates` (read-only view), `AdeTranscript` + the IDE find bar, a "Search chats" over the logs | 4 d |
| B17 | **`AdeSessions` split** | L11 | `AdeSessions` → `AdeChatLifecycle` | 2 d |
| B18 | **Docs** | U15, plus each batch's own doc lines | `user-docs/guide/ade.md`, `docs/subsystems/ade.md`, `ade-transcript.md`, `ade-sessions.md` | 0.5 d |

**Total:** about 31 focused days. B1–B4 (4.5 days) fix every High and the Medium correctness findings; with B5 and
B6 (another 4 days) the main flows read right. B7–B9 close the biggest feature gaps against the other products.

**Not in this plan (kept as "later" in [ade-plan.md](ade-plan.md)):** subagents and side sessions, the browser
preview pane, Auto-fix, merge and auto-merge from the ADE, cloud and remote control. [ade-projects.md](ade-projects.md)
is built in #2255; section 6 lists what to fix there before it merges.

## 6. Code review of PR #2255 (projects in the sidebar)

Reviewed `feat/ade-projects` at `de14c2709` against `feat/ade` (`98617fa82`): 2,662 lines of main-code diff over 13
files, read in full; the tests and docs were skimmed, not run. Not walked in the app. The design follows
[ade-projects.md](ade-projects.md) closely, the placing is done once per catalog or project-list change (never per
row), and the tests cover the tree, the folds, the keys, the combo and the IDE link well (`AdeProjectsFxTest`,
`AdeSidebarProjectsFxTest`, `AdeSessionListTest`). Two Medium findings, worth fixing before it merges, and five
Low; no High:

| # | Severity | Where | Finding | Fix |
|---|---|---|---|---|
| P1 | Medium | `AdeSessions.places` (`Path.of(g.folder())`) and `choiceFor`; `AdeSessionList.projectGroup` (`folder = p.root()`) | A remote project's heading carries its `sftp://` root as its folder, and New session turns it into `Path.of(...)`, which `Project.rootPath()`'s Javadoc says never to do. **Failure scenario:** on Windows, with any SFTP project in the IDE's list (it is listed under All projects), New session throws `InvalidPathException` (the `:` of `sftp:`) on the FX thread and the dialog never opens; on Linux and macOS the combo offers a relative path `sftp:/host/…` that shows "folder gone". | Leave remote projects out of the tree (the ADE runs no chat on a remote host) or give them no folder; build choices from `Project.rootPath()`. Test: a project list with one `sftp://` root. |
| P2 | Medium | `AdeSessionList.wantsYou` | A FAILED chat is lifted into Needs you until its next turn ends: FAILED is cleared only by another prompt, so a chat whose agent would not start, or a failure from last week, stays on top of every project for good. Before #2255 the default grouping (by folder) left it in its folder. **Failure scenario:** the Gemini CLI is not installed; one try leaves "Needs you (1)" over the whole sidebar until the chat is archived. | Lift FAILED only while unread (or until the chat is shown once); keep the ⚠ glyph in its project after that. Test: a read FAILED chat lists under its project. |
| P3 | Low | `AgentCoordinator.refreshChats` (`setInAde(ours.size())`) | "N in ADE" counts the IDE's Chats column entries (exact root or this repo's worktrees, archived included if the history keeps them), not what the ADE's heading counts (longest parent, real paths, not archived). The two numbers can differ for the same project. | Count with `AdeProjects.Matcher` over the catalog's non-archived records, or label it "Chats in ADE" without a number. |
| P4 | Low | `ProjectManager.changed()`, `WindowManager` constructor | Listeners run before the caller saves, on the caller's thread; `WindowManager`'s listener is never removed (weakly bound, but the lambda stays in the list for the index's life). | Return and keep the remover, as `AdeSessions` does. |
| P5 | Low | `AdeProjects.Matcher` | `toRealPath` for every project root on each project-list change and for each new chat folder, on the FX thread. A root on a stalled network mount blocks the UI. | Resolve roots off the FX thread, or skip `toRealPath` for roots on a network file system. |
| P6 | Low | `AdeWindowState.keys` | Keeps "the newest 500" folds, but `collapsedKeys()` writes them sorted, so the cut drops the alphabetically last, not the oldest. | Keep insertion order (a `LinkedHashSet` in the list) or say "any 500". |
| P7 | Low | `AdeSessions` owner focus listener | The open-in-an-IDE-window set refreshes only when the ADE regains focus; an IDE window closed while the ADE is in front keeps its project "in use" until then. | Call `projectsChanged()` from `WindowManager` when a window opens or closes. |

Checked and sound: `select(id)` unfolds a folded heading to show a chat (so Ctrl+1…9, notifications and T1's advance
still land); a waiting chat can never be hidden by a fold (Needs you never folds); the filter opens folds while typed;
a heading selected through a refill keeps the chat shown as the one to return to; the `ADE_STATE` v3 → v4 migration is
additive; `getAdeSidebarSort` reads an old `"status"` as the project tree without a schema change.

